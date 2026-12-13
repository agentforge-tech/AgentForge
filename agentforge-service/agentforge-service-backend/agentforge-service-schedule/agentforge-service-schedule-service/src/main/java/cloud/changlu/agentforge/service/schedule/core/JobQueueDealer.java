package cloud.changlu.agentforge.service.schedule.core;

import cloud.changlu.agentforge.service.schedule.core.JobSubmitDealer.SubmitResult;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.domain.vo.JobClient;
import cloud.changlu.agentforge.service.schedule.enums.JobQueueStageEnum;
import cloud.changlu.agentforge.service.schedule.enums.JobStatusEnum;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleExecutorProvider;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.ScheduleJobRunner;
import cloud.changlu.agentforge.service.schedule.service.support.JobQueueSupport;
import cloud.changlu.agentforge.service.schedule.service.support.ScheduleJobLogSupport;

import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;
import java.util.Date;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * 资源队列处理器（由 JobDealer 重构）：queueResourceName 维度的入队、消费与容量不足延迟重试。
 *
 * <p>内存优先策略：
 *
 * <ul>
 *   <li>入队成功后落 {@code INQUEUE} 记录，后续阶段流转在唯一 job_id 记录上更新；
 *   <li>入队失败 / 提交资源不足时，优先进入<b>内存延迟重试队列</b>（请退避）；
 *   <li>内存延迟重试队列也达到上限时溢出落 {@code schedule_job_queue}：{@code DB(0)} 由 DB 轮询重新入队， {@code
 *       NORESOURCE(3)} 由专用单线程直接重提交（不重新入队）；
 *   <li>内存去重：{@link #inFlight} 记录管道内 jobId，避免重复分发；进程内重试进度由 {@link #retryCounts} 维护。
 * </ul>
 */
@Slf4j
public class JobQueueDealer {

    private final String queueResourceName;
    private final BlockingQueue<ScheduleJobPojo> queue;
    private final DelayQueue<RetryEntry> retryDelayQueue = new DelayQueue<>();
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();
    private final Set<String> noResourceInFlight = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, Integer> retryCounts = new ConcurrentHashMap<>();
    private final JobSubmitDealer jobSubmitDealer;
    private final JobQueueSupport jobQueueSupport;
    private final ScheduleJobLogSupport scheduleJobLogSupport;
    private final ScheduleRuntimeProperties runtimeProperties;
    private final ThreadPoolExecutor consumerExecutor;
    private final ThreadPoolExecutor retryExecutor;

    public JobQueueDealer(
            String queueResourceName,
            ScheduleExecutorProvider executorProvider,
            ScheduleRuntimeProperties runtimeProperties,
            JobQueueSupport jobQueueSupport,
            ScheduleJobLogSupport scheduleJobLogSupport,
            Function<ScheduleJobPojo, JobClient> payloadBuilder,
            Function<Integer, ScheduleJobRunner> runnerResolver) {
        this.queueResourceName = queueResourceName;
        this.runtimeProperties = runtimeProperties;
        this.jobQueueSupport = jobQueueSupport;
        this.scheduleJobLogSupport = scheduleJobLogSupport;
        this.queue = new ArrayBlockingQueue<>(Math.max(1, runtimeProperties.getQueueCapacity()));
        this.jobSubmitDealer =
                new JobSubmitDealer(
                        queueResourceName,
                        executorProvider,
                        runtimeProperties,
                        payloadBuilder,
                        runnerResolver,
                        scheduleJobLogSupport,
                        jobQueueSupport);
        this.consumerExecutor =
                executorProvider.createConsumerExecutor(
                        queueResourceName, runtimeProperties.getQueueCapacity());
        consumerExecutor.execute(this::consumeLoop);
        this.retryExecutor = executorProvider.createEnqueueRetryExecutor(queueResourceName);
        retryExecutor.execute(this::retryLoop);
    }

    /** 停机：中断消费/重试线程，并级联停止提交与执行体系，避免停机期间访问已关闭的数据源。 */
    public void shutdown() {
        log.info("停止资源队列处理线程, queueResourceName={}", queueResourceName);
        consumerExecutor.shutdownNow();
        retryExecutor.shutdownNow();
        jobSubmitDealer.shutdown();
        try {
            consumerExecutor.awaitTermination(5, TimeUnit.SECONDS);
            retryExecutor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log.info("资源队列处理线程已停止, queueResourceName={}", queueResourceName);
    }

    /** dispatch 入队：内存优先，入不了再走延迟重试/溢出落库；相同 jobId 不重复入管道。 */
    public void addQueue(ScheduleJobPojo job) {
        if (!inFlight.add(job.getJobId())) {
            log.debug(
                    "实例已在调度管道中，跳过重复入队, jobId={}, queueResourceName={}",
                    job.getJobId(),
                    queueResourceName);
            return;
        }
        log.info(
                "实例准备入消费队列, jobId={}, taskId={}, aid={}, queueResourceName={}, currentQueueSize={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName,
                queue.size());
        if (queue.offer(job)) {
            log.info(
                    "实例入消费队列成功, jobId={}, taskId={}, aid={}, queueResourceName={}, queueSize={}",
                    job.getJobId(),
                    job.getTaskId(),
                    job.getAid(),
                    queueResourceName,
                    queue.size());
            // 入队成功后落 INQUEUE 记录；同一 jobId 已存在则原地更新，后续提交/终态均为更新或删除。
            jobQueueSupport.markInQueue(job, queueResourceName);
            return;
        }
        log.warn(
                "实例入队失败，队列已满，转入延迟重试, jobId={}, taskId={}, aid={}, queueResourceName={}, queueSize={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName,
                queue.size());
        retryOrPark(job, JobQueueStageEnum.DB, "入队");
    }

    /**
     * 恢复实例入队（启动恢复 / DB 轮询拉起共用）。
     *
     * <p>DB 记录在内存侧接管后即失效删除；入队失败再按内存优先策略重新延迟/溢出。
     */
    public void recoverToQueue(ScheduleJobPojo job) {
        boolean alreadyInMemory = !inFlight.add(job.getJobId());
        if (alreadyInMemory) {
            // 已在内存管道中，残留 DB 记录无意义，删除避免 DB 轮询重复拉起。
            jobQueueSupport.deleteByJobId(job.getJobId());
            log.debug(
                    "实例已在内存管道中，忽略 DB 拉起, jobId={}, queueResourceName={}",
                    job.getJobId(),
                    queueResourceName);
            return;
        }
        log.info(
                "恢复实例入消费队列, jobId={}, taskId={}, aid={}, queueResourceName={}, currentQueueSize={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName,
                queue.size());
        if (queue.offer(job)) {
            // 内存接管成功后推进为 INQUEUE；DB 轮询只捞 DB/NORESOURCE，不会重复拉起。
            jobQueueSupport.markInQueue(job, queueResourceName);
            log.info(
                    "恢复实例入消费队列成功, jobId={}, taskId={}, aid={}, queueSize={}",
                    job.getJobId(),
                    job.getTaskId(),
                    job.getAid(),
                    queue.size());
            return;
        }
        retryOrPark(job, JobQueueStageEnum.DB, "恢复入队");
    }

    public void registerRecoveredJob(ScheduleJobPojo job) {
        jobSubmitDealer.registerRecoveredJob(job);
    }

    /**
     * NORESOURCE 直接重提交：该实例已入队并消费过，仅提交受理资源不足，因此不再回主内存队列。
     *
     * <p>由专用单线程在记录到期时调用 {@link JobSubmitDealer#submitJob(ScheduleJobPojo)}；仍无资源则按退避更新 NORESOURCE 的
     * retryCount/nextRetryTime 等待下次拉起，超限置 SUBMIT_FAILED。
     */
    public void resubmitNoResource(ScheduleJobPojo job, int previousRetryCount) {
        String jobId = job.getJobId();
        if (!noResourceInFlight.add(jobId)) {
            log.debug("NORESOURCE重提交已在处理中，跳过, jobId={}", jobId);
            return;
        }
        try {
            Integer status = job.getStatus();
            boolean pending =
                    JobStatusEnum.WAIT_SUBMIT.getCode().equals(status)
                            || JobStatusEnum.SUBMITTING.getCode().equals(status);
            if (!pending) {
                log.warn("NORESOURCE重提交跳过非待提交状态, jobId={}, status={}", jobId, status);
                jobQueueSupport.deleteByJobId(jobId);
                return;
            }
            SubmitResult result = jobSubmitDealer.submitJob(job);
            if (SubmitResult.NO_RESOURCE == result) {
                handleNoResourceResubmitRetry(job, previousRetryCount);
            }
        } catch (Exception e) {
            log.error(
                    "NORESOURCE重提交异常, jobId={}, taskId={}, aid={}",
                    jobId,
                    job.getTaskId(),
                    job.getAid(),
                    e);
        } finally {
            noResourceInFlight.remove(jobId);
        }
    }

    /** NORESOURCE 直接重提交仍无资源：更新退避重试信息；超限则终止。 */
    private void handleNoResourceResubmitRetry(ScheduleJobPojo job, int previousRetryCount) {
        int retryCount = previousRetryCount + 1;
        if (retryCount > runtimeProperties.getRetryMaxTimes()) {
            terminateRetry(job, "资源不足重提交重试超限");
            return;
        }
        Date nextRetryTime = new Date(System.currentTimeMillis() + backoffMs(retryCount));
        jobQueueSupport.markNoResource(job, queueResourceName, retryCount, nextRetryTime);
        log.warn(
                "NORESOURCE重提交仍无资源，更新下次重试, jobId={}, taskId={}, aid={}, retryCount={}, nextRetryTime={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                retryCount,
                nextRetryTime);
    }

    /** 提交资源不足时的挂起处理：内存延迟重试优先，队列不足溢出 NORESOURCE 落库。 */
    private void handleNoResource(ScheduleJobPojo job) {
        retryOrPark(job, JobQueueStageEnum.NORESOURCE, "资源不足");
    }

    /**
     * 统一的重试/溢出处理：先进内存延迟队列；延迟队列已满才落 DB。
     *
     * @param parkStage 溢出落库时的 stage（入队失败=DB，资源不足=NORESOURCE）
     */
    private void retryOrPark(ScheduleJobPojo job, JobQueueStageEnum parkStage, String scene) {
        int retryCount = incrementRetryCount(job.getJobId());
        if (retryCount > runtimeProperties.getRetryMaxTimes()) {
            terminateRetry(job, scene + "重试超限");
            return;
        }
        Date nextRetryTime = new Date(System.currentTimeMillis() + backoffMs(retryCount));
        if (retryDelayQueue.size() < runtimeProperties.getRetryQueueCapacity()) {
            retryDelayQueue.offer(new RetryEntry(job, nextRetryTime));
            log.info(
                    "实例{}转入内存延迟重试, jobId={}, retryCount={}, nextRetryTime={}",
                    scene,
                    job.getJobId(),
                    retryCount,
                    nextRetryTime);
            return;
        }
        if (JobQueueStageEnum.NORESOURCE == parkStage) {
            jobQueueSupport.markNoResource(job, queueResourceName, retryCount, nextRetryTime);
        } else {
            jobQueueSupport.markDb(job, queueResourceName, retryCount, nextRetryTime);
        }
        log.warn(
                "内存延迟重试队列已满，实例{}溢出落库 stage={}, jobId={}, retryCount={}, nextRetryTime={}",
                scene,
                parkStage,
                job.getJobId(),
                retryCount,
                nextRetryTime);
    }

    /** 超过最大重试次数：终止重试，删除 schedule_job_queue 记录 + 实例置 SUBMIT_FAILED + expand 日志。 */
    private void terminateRetry(ScheduleJobPojo job, String reason) {
        inFlight.remove(job.getJobId());
        retryCounts.remove(job.getJobId());
        jobQueueSupport.deleteByJobId(job.getJobId());
        scheduleJobLogSupport.updateJobStatusAndExpandLog(
                job,
                Arrays.asList(
                        JobStatusEnum.WAIT_SUBMIT.getCode(), JobStatusEnum.SUBMITTING.getCode()),
                JobStatusEnum.SUBMIT_FAILED,
                JobStatusEnum.RUN_FAILED,
                reason,
                null,
                null);
        log.warn(
                "实例重试超限终止, jobId={}, taskId={}, aid={}, reason={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                reason);
    }

    private int incrementRetryCount(String jobId) {
        return retryCounts.merge(jobId, 1, Integer::sum);
    }

    private void resetRetryState(String jobId) {
        inFlight.remove(jobId);
        retryCounts.remove(jobId);
    }

    /**
     * 计算第 {@code retryCount} 次重试的退避毫秒数。
     *
     * <p>采用指数退避：以 {@code retryBaseDelayMs} 为基数，重试次数每增加一次翻倍（base * 2^(retryCount-1)）， 并以 {@code
     * retryMaxDelayMs}（且不低于基数）作为上限，避免队列持续拥塞时无界等待。 当位移达到 20 次时直接取上限，防止 {@code 1L << shift}
     * 溢出或产生无意义的大位移。
     *
     * <p>示例：base=1000ms、max=60000ms 时，第 1~3 次重试分别等待 1000ms、2000ms、4000ms， 之后继续翻倍，直到达到 60000ms
     * 后固定为上限。
     *
     * @param retryCount 当前重试次数，从 1 开始；小于 1 时按首次重试处理
     * @return 本次重试前的等待毫秒数，范围在 {@code [base, max]} 之间
     */
    private long backoffMs(int retryCount) {
        long base = Math.max(1L, runtimeProperties.getRetryBaseDelayMs());
        long max = Math.max(base, runtimeProperties.getRetryMaxDelayMs());
        int shift = Math.max(0, retryCount - 1);
        long delay = shift >= 20 ? max : base * (1L << shift);
        return Math.min(delay, max);
    }

    private void consumeLoop() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                ScheduleJobPojo job = queue.take();
                log.info(
                        "消费队列获取到实例，开始提交执行, jobId={}, taskId={}, aid={}, queueResourceName={}, remainQueueSize={}",
                        job.getJobId(),
                        job.getTaskId(),
                        job.getAid(),
                        queueResourceName,
                        queue.size());
                SubmitResult result = jobSubmitDealer.submitJob(job);
                // 提交后（无论成功/失败/资源不足挂起）状态已离开 WAIT_SUBMIT，可释放内存去重占位。
                resetRetryState(job.getJobId());
                if (result == SubmitResult.NO_RESOURCE) {
                    handleNoResource(job);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("调度消费线程被中断, queueResourceName={}", queueResourceName);
            } catch (Exception e) {
                log.error("调度消费线程异常, queueResourceName={}", queueResourceName, e);
            }
        }
    }

    private void retryLoop() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                RetryEntry entry = retryDelayQueue.take();
                ScheduleJobPojo job = entry.getJob();
                if (queue.offer(job)) {
                    jobQueueSupport.markInQueue(job, queueResourceName);
                    log.info(
                            "延迟重试实例重新入队成功, jobId={}, queueResourceName={}, queueSize={}",
                            job.getJobId(),
                            queueResourceName,
                            queue.size());
                    continue;
                }
                retryOrPark(job, JobQueueStageEnum.DB, "重试入队");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("入队重试线程被中断, queueResourceName={}", queueResourceName);
            } catch (Exception e) {
                log.error("入队重试线程异常, queueResourceName={}", queueResourceName, e);
            }
        }
    }

    private static class RetryEntry implements Delayed {
        private final ScheduleJobPojo job;
        private final long nextRetryAt;

        private RetryEntry(ScheduleJobPojo job, Date nextRetryTime) {
            this.job = job;
            this.nextRetryAt = nextRetryTime.getTime();
        }

        public ScheduleJobPojo getJob() {
            return job;
        }

        @Override
        public long getDelay(TimeUnit unit) {
            return unit.convert(nextRetryAt - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
        }

        @Override
        public int compareTo(Delayed other) {
            return Long.compare(this.nextRetryAt, ((RetryEntry) other).nextRetryAt);
        }
    }
}
