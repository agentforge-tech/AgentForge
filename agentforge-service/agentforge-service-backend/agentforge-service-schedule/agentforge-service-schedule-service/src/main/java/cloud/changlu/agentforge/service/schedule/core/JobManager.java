package cloud.changlu.agentforge.service.schedule.core;

import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobMapper;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleTaskShadeMapper;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobQueuePojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.vo.JobClient;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleExecutorProvider;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.ScheduleJobDispatcher;
import cloud.changlu.agentforge.service.schedule.service.ScheduleJobRunner;
import cloud.changlu.agentforge.service.schedule.service.support.JobQueueSupport;
import cloud.changlu.agentforge.service.schedule.service.support.ScheduleJobLogSupport;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 调度管道管理器：按 queueResourceName 路由到资源队列处理器（{@link JobQueueDealer}）。
 *
 * <p>dispatch 内存优先，不预写 schedule_job_queue；仅当内存队列/延迟重试队列不足时才溢出落库。 另起 DB 轮询线程， 将已到期的 DB(0)
 * 记录重新拉入内存队列，形成“内存优先 + DB 兜底”的闭环；NORESOURCE(3) 由独立单线程直接重提交，不重新入队。
 */
@Slf4j
@Component
public class JobManager implements ScheduleJobDispatcher {

    /** 初步阶段平台尚无租户/集群概念，全局单一资源队列。 */
    public static final String DEFAULT_QUEUE_RESOURCE = "default";

    @Autowired private ScheduleExecutorProvider executorProvider;

    @Autowired private ScheduleRuntimeProperties runtimeProperties;

    @Autowired private ScheduleJobMapper scheduleJobMapper;

    @Autowired private ScheduleTaskShadeMapper scheduleTaskShadeMapper;

    @Autowired private ScheduleJobRunner scheduleJobRunner;

    @Autowired private ScheduleJobLogSupport scheduleJobLogSupport;

    @Autowired private JobQueueSupport jobQueueSupport;

    private final Map<String, JobQueueDealer> dealerMap = new ConcurrentHashMap<>();

    private volatile boolean stopped = false;

    private ScheduledExecutorService queueRescanExecutor;

    private ScheduledExecutorService noResourceRescanExecutor;

    @PostConstruct
    public void initQueueRescan() {
        queueRescanExecutor = executorProvider.createQueueRescanExecutor("global");
        long interval = Math.max(500L, runtimeProperties.getDbRescanIntervalMs());
        queueRescanExecutor.scheduleWithFixedDelay(
                this::rescanPendingQueue, interval, interval, TimeUnit.MILLISECONDS);
        log.info("schedule_job_queue DB轮询拉起任务已启动, intervalMs={}", interval);

        noResourceRescanExecutor = executorProvider.createNoResourceRescanExecutor("global");
        noResourceRescanExecutor.scheduleWithFixedDelay(
                this::rescanNoResourceQueue, interval, interval, TimeUnit.MILLISECONDS);
        log.info("schedule_job_queue NORESOURCE重提交任务已启动, intervalMs={}", interval);
    }

    /** 停机钩子：先停 DB 轮询与各资源队列处理线程，再停执行体系，最后停状态轮询，避免线程打到已关闭的数据源。 */
    @PreDestroy
    public void shutdown() {
        stopped = true;
        if (queueRescanExecutor != null) {
            queueRescanExecutor.shutdownNow();
        }
        if (noResourceRescanExecutor != null) {
            noResourceRescanExecutor.shutdownNow();
        }
        for (Map.Entry<String, JobQueueDealer> entry : dealerMap.entrySet()) {
            try {
                entry.getValue().shutdown();
            } catch (Exception e) {
                log.error("关闭资源队列处理器异常, queueResourceName={}", entry.getKey(), e);
            }
        }
        log.info("调度管道已停止, dealerCount={}", dealerMap.size());
    }

    /**
     * 组装执行载荷：查任务表取 taskType/taskConf 等执行所需字段（Runner 路由与配置解析在此收口）， 载荷不暴露 DB POJO，Runner 拿到的是自包含的
     * {@link JobClient}。
     */
    public JobClient buildJobClient(ScheduleJobPojo job) {
        ScheduleTaskShadePojo task =
                job.getTaskId() == null
                        ? null
                        : scheduleTaskShadeMapper.selectById(job.getTaskId());
        String userId =
                StringUtils.hasText(job.getUserId())
                        ? job.getUserId()
                        : task == null ? null : task.getUserId();
        return JobClient.builder()
                .jobId(job.getJobId())
                .taskId(job.getTaskId())
                .taskType(task == null ? null : task.getTaskType())
                .aid(job.getAid())
                .userId(userId)
                .cycTime(job.getCycTime())
                .taskConf(task == null ? null : task.getTaskConf())
                .build();
    }

    /**
     * 按任务类型路由执行器（taskType 由 {@link #buildJobClient} 载荷携带，路由免查库）。
     *
     * <p>当前仅 Agent 类型（1）；无法匹配 Runner 时返回 null，由调用方落"暂不支持的任务类型"错误。
     */
    public ScheduleJobRunner resolveRunner(Integer taskType) {
        if (taskType != null && scheduleJobRunner.supports(taskType)) {
            return scheduleJobRunner;
        }
        log.warn("未找到匹配的任务执行器, taskType={}", taskType);
        return null;
    }

    /**
     * 资源名解析：初步阶段全局统一为 {@link #DEFAULT_QUEUE_RESOURCE}。
     *
     * <p>后续集群/租户/组件概念引入后在此实现映射规则，dealerMap 按新资源名自然分裂出多个 JobQueueDealer。
     */
    public String resolveQueueResourceName(ScheduleJobPojo job) {
        return DEFAULT_QUEUE_RESOURCE;
    }

    @Override
    public void dispatch(ScheduleJobPojo job) {
        if (stopped) {
            log.warn("调度管道已停止，拒绝分发实例, jobId={}", job.getJobId());
            return;
        }
        String queueResourceName = resolveQueueResourceName(job);
        log.info(
                "分发实例到资源队列处理器, jobId={}, taskId={}, aid={}, queueResourceName={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName);
        JobQueueDealer dealer = dealerMap.computeIfAbsent(queueResourceName, this::buildDealer);
        dealer.addQueue(job);
    }

    public void recoverToQueue(String queueResourceName, ScheduleJobPojo job) {
        if (stopped) {
            log.warn("调度管道已停止，忽略恢复入队, jobId={}", job.getJobId());
            return;
        }
        log.info(
                "恢复实例到资源队列处理器, jobId={}, taskId={}, aid={}, queueResourceName={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName);
        JobQueueDealer dealer =
                dealerMap.computeIfAbsent(
                        queueResourceName == null ? DEFAULT_QUEUE_RESOURCE : queueResourceName,
                        this::buildDealer);
        dealer.recoverToQueue(job);
    }

    public void resubmitNoResource(
            String queueResourceName, ScheduleJobPojo job, int previousRetryCount) {
        if (stopped) {
            log.warn("调度管道已停止，忽略 NORESOURCE 重提交, jobId={}", job.getJobId());
            return;
        }
        JobQueueDealer dealer =
                dealerMap.computeIfAbsent(
                        queueResourceName == null ? DEFAULT_QUEUE_RESOURCE : queueResourceName,
                        this::buildDealer);
        dealer.resubmitNoResource(job, previousRetryCount);
    }

    public void registerRecoveredJob(String queueResourceName, ScheduleJobPojo job) {
        if (stopped) {
            log.warn("调度管道已停止，忽略恢复注册, jobId={}", job.getJobId());
            return;
        }
        log.info(
                "恢复实例状态监听, jobId={}, taskId={}, aid={}, queueResourceName={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName);
        JobQueueDealer dealer =
                dealerMap.computeIfAbsent(
                        queueResourceName == null ? DEFAULT_QUEUE_RESOURCE : queueResourceName,
                        this::buildDealer);
        dealer.registerRecoveredJob(job);
    }

    /** DB 轮询：将已到期的 DB(0) 记录重新拉入内存队列（内存侧接管后推进为 INQUEUE）。 */
    private void rescanPendingQueue() {
        if (stopped) {
            return;
        }
        try {
            int batch = Math.max(1, runtimeProperties.getDispatchBatchSize());
            List<ScheduleJobQueuePojo> due = jobQueueSupport.listDueDbForRescan(new Date(), batch);
            if (due == null || due.isEmpty()) {
                return;
            }
            for (ScheduleJobQueuePojo record : due) {
                ScheduleJobPojo job = scheduleJobMapper.selectByJobId(record.getJobId());
                if (job == null) {
                    log.warn("DB轮询拉起实例不存在，清理队列记录, jobId={}", record.getJobId());
                    jobQueueSupport.deleteByJobId(record.getJobId());
                    continue;
                }
                log.info(
                        "DB轮询拉起待入队实例, jobId={}, stage={}, queueResourceName={}",
                        job.getJobId(),
                        record.getStage(),
                        record.getQueueResourceName());
                JobQueueDealer dealer =
                        dealerMap.computeIfAbsent(
                                record.getQueueResourceName() == null
                                        ? DEFAULT_QUEUE_RESOURCE
                                        : record.getQueueResourceName(),
                                this::buildDealer);
                dealer.recoverToQueue(job);
            }
        } catch (Exception e) {
            log.error("schedule_job_queue DB轮询拉起异常", e);
        }
    }

    /** NORESOURCE 专用轮询：单线程直接重提交，不重新入队。 */
    private void rescanNoResourceQueue() {
        if (stopped) {
            return;
        }
        try {
            int batch = Math.max(1, runtimeProperties.getDispatchBatchSize());
            List<ScheduleJobQueuePojo> due =
                    jobQueueSupport.listDueNoResourceForRescan(new Date(), batch);
            if (due == null || due.isEmpty()) {
                return;
            }
            for (ScheduleJobQueuePojo record : due) {
                ScheduleJobPojo job = scheduleJobMapper.selectByJobId(record.getJobId());
                if (job == null) {
                    log.warn("NORESOURCE轮询实例不存在，清理队列记录, jobId={}", record.getJobId());
                    jobQueueSupport.deleteByJobId(record.getJobId());
                    continue;
                }
                log.info(
                        "NORESOURCE轮询拉起待重提交实例, jobId={}, queueResourceName={}, retryCount={}",
                        job.getJobId(),
                        record.getQueueResourceName(),
                        record.getRetryCount());
                JobQueueDealer dealer =
                        dealerMap.computeIfAbsent(
                                record.getQueueResourceName() == null
                                        ? DEFAULT_QUEUE_RESOURCE
                                        : record.getQueueResourceName(),
                                this::buildDealer);
                dealer.resubmitNoResource(
                        job, record.getRetryCount() == null ? 0 : record.getRetryCount());
            }
        } catch (Exception e) {
            log.error("schedule_job_queue NORESOURCE重提交异常", e);
        }
    }

    private JobQueueDealer buildDealer(String queueResourceName) {
        log.info("初始化资源队列处理器, queueResourceName={}", queueResourceName);
        return new JobQueueDealer(
                queueResourceName,
                executorProvider,
                runtimeProperties,
                jobQueueSupport,
                scheduleJobLogSupport,
                this::buildJobClient,
                this::resolveRunner);
    }
}
