package cloud.changlu.agentforge.service.schedule.core;

import cloud.changlu.agentforge.service.schedule.domain.vo.JobClient;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobRunResultVo;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleRunState;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleExecutorProvider;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.ScheduleJobRunner;
import cloud.changlu.agentforge.service.schedule.utils.ScheduleJobUtils;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.util.Date;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * 执行客户端代理（由 ClientOperator 重构）：受理与执行分离的异步模型。
 *
 * <ul>
 *   <li>受理路径（同步、非阻塞）：{@link #submit(JobClient)} 受理队列 offer + 生成 applicationId + 注册 executionMap
 *       即返回结果对象；队列满返回 {@code NO_RESOURCE} 受理结果（资源不足判定点），不再以异常表达；
 *   <li>执行路径（异步、单独线程）：内部消费线程从受理队列 take → 阻塞式提交运行线程池 → executeJob →
 *       Runner.run；执行背压内移为受理队列水位上涨，不传导调度消费线程；
 *   <li>状态获取路径：execution 受理即注册，JobStatusDealer 全程可见（SUBMITTED→RUNNING→终态）。
 * </ul>
 */
@Slf4j
public class ClientProxy {

    private final String queueResourceName;
    private final ThreadPoolExecutor runnerExecutor;
    private final Function<Integer, ScheduleJobRunner> runnerResolver;
    private final BlockingQueue<JobClient> acceptQueue;
    private final ThreadPoolExecutor acceptConsumerExecutor;
    private final Map<String, ClientJobExecution> executionMap = new ConcurrentHashMap<>();

    public ClientProxy(
            String queueResourceName,
            ScheduleExecutorProvider executorProvider,
            ScheduleRuntimeProperties runtimeProperties,
            Function<Integer, ScheduleJobRunner> runnerResolver) {
        this.queueResourceName = queueResourceName;
        this.runnerResolver = runnerResolver;
        this.runnerExecutor =
                executorProvider.createRunnerExecutor(
                        queueResourceName,
                        runtimeProperties.getRunPoolCoreSize(),
                        runtimeProperties.getRunPoolMaxSize(),
                        runtimeProperties.getRunPoolQueueCapacity());
        this.acceptQueue =
                new ArrayBlockingQueue<>(Math.max(1, runtimeProperties.getSubmitQueueCapacity()));
        this.acceptConsumerExecutor =
                executorProvider.createSubmitConsumerExecutor(queueResourceName);
        acceptConsumerExecutor.execute(this::acceptConsumeLoop);
    }

    /** 停机：先停受理消费线程，再等待运行线程池中的实例收尾（超时后强制中断）。 */
    public void shutdown() {
        log.info("停止执行客户端代理, queueResourceName={}", queueResourceName);
        acceptConsumerExecutor.shutdownNow();
        runnerExecutor.shutdown();
        try {
            if (!runnerExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                runnerExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            runnerExecutor.shutdownNow();
        }
        log.info("执行客户端代理已停止, queueResourceName={}", queueResourceName);
    }

    /**
     * 受理提交（异步，不等执行）。
     *
     * @return 受理结果：受理成功携带 applicationId 与 {@link ClientJobState#SUBMITTED}；受理队列已满时 state 为 {@link
     *     ClientJobState#NO_RESOURCE}，由调用方按状态判定，而非异常
     */
    public ClientSubmitResult submit(JobClient jobClient) {
        String jobId = jobClient == null ? null : jobClient.getJobId();
        if (!StringUtils.hasText(jobId)) {
            throw new IllegalArgumentException("job不能为空");
        }
        if (runnerExecutor.isShutdown()) {
            throw new IllegalStateException("运行线程池已关闭");
        }
        ClientJobExecution execution = new ClientJobExecution(jobId);
        String applicationId = ScheduleJobUtils.buildApplicationId(jobId);
        execution.setApplicationId(applicationId);
        if (executionMap.putIfAbsent(jobId, execution) != null) {
            throw new IllegalStateException("任务已提交, jobId=" + jobId);
        }
        jobClient.setApplicationId(applicationId);
        if (!acceptQueue.offer(jobClient)) {
            executionMap.remove(jobId);
            return ClientSubmitResult.noResource(jobId, applicationId, queueResourceName);
        }
        return ClientSubmitResult.accepted(
                jobId, applicationId, execution.getState(), queueResourceName);
    }

    public ClientJobExecution getExecution(String jobId) {
        if (!StringUtils.hasText(jobId)) {
            return null;
        }
        return executionMap.get(jobId);
    }

    public void remove(String jobId) {
        if (StringUtils.hasText(jobId)) {
            executionMap.remove(jobId);
        }
    }

    private void acceptConsumeLoop() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                // 受理队列 take：submit() 只做受理（offer + 注册 executionMap），实际提交运行线程池由本消费线程异步执行，
                // 执行背压内移为受理队列水位上涨，不传导调度消费线程。
                JobClient jobClient = acceptQueue.take();
                submitBlocking(jobClient);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("提交受理消费线程被中断, queueResourceName={}", queueResourceName);
            } catch (Exception e) {
                log.error("提交受理消费线程异常, queueResourceName={}", queueResourceName, e);
            }
        }
    }

    /**
     * 阻塞式提交：按 jobId 命中受理态后提交运行线程池。
     *
     * <p>★★ key 口径必须是 {@code jobId}（业务唯一键）：与 {@link #submit(JobClient)} 的 {@code
     * executionMap.putIfAbsent(jobId, execution)} 注册、{@link #getExecution(String)}/{@link
     * #remove(String)} 以及 JobStatusDealer 终态清理同口径。曾误用 DB 主键 {@code
     * pojo.getId()}（Long）查找，Map.get(Object) 编译不报错但永远 miss，导致实例被静默跳过、永远进不了运行线程池。
     *
     * <p>未命中（execution==null）说明受理态已被移除（终态清理/停机清理/幂等去重），跳过避免脏数据进入执行； 命中后包装 FutureTask
     * 提交运行线程池，池满时改走队列手写 put 背压（不丢任务、不阻塞本线程自旋）。
     */
    private void submitBlocking(JobClient jobClient) throws InterruptedException {
        ClientJobExecution execution = executionMap.get(jobClient.getJobId());
        if (execution == null) {
            log.warn(
                    "提交受理消费未命中执行态，跳过, jobId={}, queueResourceName={}",
                    jobClient.getJobId(),
                    queueResourceName);
            return;
        }
        FutureTask<Void> task =
                new FutureTask<>(
                        () -> {
                            executeJob(jobClient, execution);
                            return null;
                        });
        while (true) {
            try {
                runnerExecutor.execute(task);
                return;
            } catch (RejectedExecutionException e) {
                runnerExecutor.getQueue().put(task);
                return;
            }
        }
    }

    private void executeJob(JobClient jobClient, ClientJobExecution execution) {
        Date startTime = new Date();
        execution.setStartTime(startTime);
        execution.setState(ClientJobState.RUNNING);
        log.info(
                "实例开始执行, jobId={}, taskId={}, aid={}, startTime={}",
                jobClient.getJobId(),
                jobClient.getTaskId(),
                jobClient.getAid(),
                startTime);
        try {
            // 按载荷 taskType 路由执行器（免查库）；配置解析由 Runner 按自身任务模型完成。
            ScheduleJobRunner runner =
                    jobClient.getTaskType() == null
                            ? null
                            : runnerResolver.apply(jobClient.getTaskType());
            if (runner == null) {
                throw new IllegalStateException("暂不支持的任务类型, taskId=" + jobClient.getTaskId());
            }
            ScheduleJobRunResultVo runResult = runner.run(jobClient);
            execution.setRunResult(runResult);
            execution.setEndTime(new Date());
            ClientJobState finalState = resolveClientJobState(runResult);
            log.info(
                    "实例运行结果返回, jobId={}, taskId={}, aid={}, stateCode={}, stateDesc={}, sessionId={}, res={}",
                    jobClient.getJobId(),
                    jobClient.getTaskId(),
                    jobClient.getAid(),
                    runResult == null ? null : runResult.getStateCode(),
                    runResult == null ? null : runResult.getStateDesc(),
                    runResult == null ? null : runResult.getSessionId(),
                    runResult == null ? null : runResult.getRes());
            execution.setState(finalState);
            if (finalState == ClientJobState.FAILED) {
                execution.setErrorMsg(buildRunResultErrorMsg(runResult));
            }
            log.info(
                    "实例执行完成, jobId={}, taskId={}, aid={}, sessionId={}, resLength={}",
                    jobClient.getJobId(),
                    jobClient.getTaskId(),
                    jobClient.getAid(),
                    runResult == null ? null : runResult.getSessionId(),
                    runResult == null || runResult.getRes() == null
                            ? 0
                            : runResult.getRes().length());
        } catch (Exception e) {
            execution.setErrorMsg(e.getMessage());
            execution.setEndTime(new Date());
            execution.setState(ClientJobState.FAILED);
            log.error(
                    "实例运行失败, jobId={}, taskId={}, aid={}",
                    jobClient.getJobId(),
                    jobClient.getTaskId(),
                    jobClient.getAid(),
                    e);
        }
    }

    private ClientJobState resolveClientJobState(ScheduleJobRunResultVo runResult) {
        if (runResult == null) {
            return ClientJobState.FAILED;
        }
        ScheduleRunState state = runResult.getState();
        if (state == null) {
            return ClientJobState.FAILED;
        }
        switch (state) {
            case SUCCESS:
                return ClientJobState.SUCCESS;
            case MODEL_CALL_ERROR:
            case CANCEL:
            case MAX_STEPS:
            case UNKNOWN:
            default:
                return ClientJobState.FAILED;
        }
    }

    private String buildRunResultErrorMsg(ScheduleJobRunResultVo runResult) {
        if (runResult == null) {
            return "调度任务运行结果为空";
        }
        String res = runResult.getRes();
        if (res != null && !res.trim().isEmpty()) {
            return res;
        }
        return runResult.getStateDesc();
    }

    @Getter
    public static class ClientJobExecution {
        private final String jobId;
        private volatile ClientJobState state;
        private volatile Date startTime;
        private volatile Date endTime;
        private volatile String errorMsg;
        private String applicationId;
        private volatile ScheduleJobRunResultVo runResult;

        public ClientJobExecution(String jobId) {
            this.jobId = jobId;
            this.state = ClientJobState.SUBMITTED;
        }

        public boolean isRunning() {
            return state == ClientJobState.RUNNING;
        }

        public boolean isTerminal() {
            return state == ClientJobState.SUCCESS || state == ClientJobState.FAILED;
        }

        public boolean isSuccess() {
            return state == ClientJobState.SUCCESS;
        }

        public void setState(ClientJobState state) {
            this.state = state;
        }

        public void setStartTime(Date startTime) {
            this.startTime = startTime;
        }

        public void setEndTime(Date endTime) {
            this.endTime = endTime;
        }

        public void setErrorMsg(String errorMsg) {
            this.errorMsg = errorMsg;
        }

        public void setRunResult(ScheduleJobRunResultVo runResult) {
            this.runResult = runResult;
        }

        public String getApplicationId() {
            return applicationId;
        }

        public void setApplicationId(String applicationId) {
            this.applicationId = applicationId;
        }
    }

    /** 受理提交结果：受理凭证 applicationId + 本次提交状态。 */
    @Getter
    public static class ClientSubmitResult {
        private final String jobId;
        private final String applicationId;
        private final ClientJobState state;
        private final String message;
        private final String queueResourceName;

        private ClientSubmitResult(
                String jobId,
                String applicationId,
                ClientJobState state,
                String message,
                String queueResourceName) {
            this.jobId = jobId;
            this.applicationId = applicationId;
            this.state = state;
            this.message = message;
            this.queueResourceName = queueResourceName;
        }

        /** 受理成功：state 固定为 {@link ClientJobState#SUBMITTED}。 */
        public static ClientSubmitResult accepted(
                String jobId,
                String applicationId,
                ClientJobState state,
                String queueResourceName) {
            return new ClientSubmitResult(jobId, applicationId, state, "受理成功", queueResourceName);
        }

        /** 受理队列已满：state 为 {@link ClientJobState#NO_RESOURCE}，资源不足挂起，不视为失败终态。 */
        public static ClientSubmitResult noResource(
                String jobId, String applicationId, String queueResourceName) {
            return new ClientSubmitResult(
                    jobId,
                    applicationId,
                    ClientJobState.NO_RESOURCE,
                    "提交受理队列已满, queueResourceName=" + queueResourceName,
                    queueResourceName);
        }
    }

    @Getter
    public enum ClientJobState {
        SUBMITTED,
        RUNNING,
        SUCCESS,
        FAILED,
        /** 受理队列已满，提交资源不足挂起（非执行态，不进入 executionMap）。 */
        NO_RESOURCE
    }
}
