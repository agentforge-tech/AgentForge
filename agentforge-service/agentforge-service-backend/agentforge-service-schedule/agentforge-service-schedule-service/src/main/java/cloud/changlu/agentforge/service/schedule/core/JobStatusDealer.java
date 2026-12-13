package cloud.changlu.agentforge.service.schedule.core;

import cloud.changlu.agentforge.service.schedule.core.ClientProxy.ClientJobExecution;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobRunResultVo;
import cloud.changlu.agentforge.service.schedule.enums.JobStatusEnum;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleExecutorProvider;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.support.JobQueueSupport;
import cloud.changlu.agentforge.service.schedule.service.support.ScheduleJobLogSupport;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
public class JobStatusDealer {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final String queueResourceName;
    private final ClientProxy clientProxy;
    private final ScheduleJobLogSupport scheduleJobLogSupport;
    private final JobQueueSupport jobQueueSupport;

    private final Map<String, TrackedJobExecution> trackedJobMap = new ConcurrentHashMap<>();

    private final ScheduledExecutorService statusMonitorExecutor;

    public JobStatusDealer(
            ScheduleExecutorProvider executorProvider,
            ScheduleJobLogSupport scheduleJobLogSupport,
            ScheduleRuntimeProperties runtimeProperties,
            String queueResourceName,
            ClientProxy clientProxy,
            JobQueueSupport jobQueueSupport) {
        this.queueResourceName = queueResourceName;
        this.clientProxy = clientProxy;
        this.scheduleJobLogSupport = scheduleJobLogSupport;
        this.jobQueueSupport = jobQueueSupport;
        this.statusMonitorExecutor =
                executorProvider.createStatusMonitorExecutor(queueResourceName);
        statusMonitorExecutor.scheduleWithFixedDelay(
                this::monitorTrackedJobs,
                runtimeProperties.getStatusPollIntervalMs(),
                runtimeProperties.getStatusPollIntervalMs(),
                TimeUnit.MILLISECONDS);
    }

    public void shutdown() {
        statusMonitorExecutor.shutdownNow();
    }

    public void registerSubmittedJob(ScheduleJobPojo job, String applicationId) {
        log.info(
                "注册实例状态监听, jobId={}, taskId={}, aid={}, applicationId={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                applicationId);
        trackedJobMap.put(job.getJobId(), new TrackedJobExecution(job, applicationId));
    }

    private void monitorTrackedJobs() {
        for (TrackedJobExecution tracked : trackedJobMap.values()) {
            try {
                monitorTrackedJob(tracked);
            } catch (Exception e) {
                log.error("轮询监控任务状态异常, jobId={}", tracked.getJob().getJobId(), e);
            }
        }
    }

    private void monitorTrackedJob(TrackedJobExecution tracked) throws Exception {
        ClientJobExecution execution = clientProxy.getExecution(tracked.getJob().getJobId());
        if (execution == null) {
            handleServerDown(tracked);
            return;
        }
        log.info(
                "轮询实例状态, jobId={}, taskId={}, aid={}, queueResourceName={}, clientState={}, startTime={}, endTime={}, hasResult={}, errorMsg={}",
                tracked.getJob().getJobId(),
                tracked.getJob().getTaskId(),
                tracked.getJob().getAid(),
                queueResourceName,
                execution.getState(),
                execution.getStartTime(),
                execution.getEndTime(),
                execution.getRunResult() != null,
                execution.getErrorMsg());

        if (execution.isRunning() && !tracked.isRunningMarked()) {
            markRunning(tracked, execution.getStartTime());
        }
        if (!execution.isTerminal()) {
            return;
        }
        if (!tracked.isRunningMarked() && execution.getStartTime() != null) {
            markRunning(tracked, execution.getStartTime());
        }
        if (execution.isSuccess()) {
            scheduleJobLogSupport.updateJobStatusAndExpandLog(
                    tracked.getJob(),
                    Collections.singletonList(JobStatusEnum.RUNNING.getCode()),
                    JobStatusEnum.RUN_SUCCESS,
                    JobStatusEnum.RUN_SUCCESS,
                    buildSuccessLogInfo(execution.getRunResult()),
                    null,
                    execution.getEndTime());
            log.info(
                    "实例运行成功, jobId={}, taskId={}, aid={}, endTime={}",
                    tracked.getJob().getJobId(),
                    tracked.getJob().getTaskId(),
                    tracked.getJob().getAid(),
                    execution.getEndTime());
        } else {
            scheduleJobLogSupport.updateJobStatusAndExpandLog(
                    tracked.getJob(),
                    Collections.singletonList(JobStatusEnum.RUNNING.getCode()),
                    JobStatusEnum.RUN_FAILED,
                    JobStatusEnum.RUN_FAILED,
                    "实例运行失败: " + execution.getErrorMsg(),
                    null,
                    execution.getEndTime());
            log.warn(
                    "实例运行失败, jobId={}, taskId={}, aid={}, errorMsg={}",
                    tracked.getJob().getJobId(),
                    tracked.getJob().getTaskId(),
                    tracked.getJob().getAid(),
                    execution.getErrorMsg());
        }
        jobQueueSupport.deleteByJobId(tracked.getJob().getJobId());
        removeTracked(tracked);
    }

    /**
     * 服务异常重启判定：已提交（stage=SUBMITTED）但内存执行态丢失（execution==null）。
     *
     * <p>Agent 任务为内存本地任务，重启后 execution 必为 null，置 {@link JobStatusEnum#RUN_FAILED_SERVER_DOWN}
     * 以区分业务失败；同步删除 schedule_job_queue 记录并在 expand 日志记录原因。
     */
    private void handleServerDown(TrackedJobExecution tracked) {
        String logInfo = "当前任务状态异常，判定为服务异常重启导致";
        if (tracked.getApplicationId() != null) {
            logInfo = logInfo + "（applicationId=" + tracked.getApplicationId() + "）";
        }
        Date now = new Date();
        scheduleJobLogSupport.updateJobStatusAndExpandLog(
                tracked.getJob(),
                Arrays.asList(
                        JobStatusEnum.SUBMITTING.getCode(),
                        JobStatusEnum.SUBMIT_SUCCESS.getCode(),
                        JobStatusEnum.RUNNING.getCode()),
                JobStatusEnum.RUN_FAILED_SERVER_DOWN,
                JobStatusEnum.RUN_FAILED_SERVER_DOWN,
                logInfo,
                null,
                now);
        jobQueueSupport.deleteByJobId(tracked.getJob().getJobId());
        log.warn(
                "轮询实例状态未命中执行态并已置服务重启失败, jobId={}, taskId={}, aid={}, applicationId={}",
                tracked.getJob().getJobId(),
                tracked.getJob().getTaskId(),
                tracked.getJob().getAid(),
                tracked.getApplicationId());
        removeTracked(tracked);
    }

    private void removeTracked(TrackedJobExecution tracked) {
        trackedJobMap.remove(tracked.getJob().getJobId());
        clientProxy.remove(tracked.getJob().getJobId());
        log.info(
                "实例状态监听移除完成, jobId={}, taskId={}, aid={}",
                tracked.getJob().getJobId(),
                tracked.getJob().getTaskId(),
                tracked.getJob().getAid());
    }

    private String buildSuccessLogInfo(ScheduleJobRunResultVo runResult) {
        if (runResult == null) {
            return "{\"message\":\"实例运行完成\"}";
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(runResult);
        } catch (Exception e) {
            return "{\"sessionId\":"
                    + quote(runResult.getSessionId())
                    + ",\"res\":"
                    + quote(runResult.getRes())
                    + "}";
        }
    }

    private String quote(String value) {
        if (value == null) {
            return "null";
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private void markRunning(TrackedJobExecution tracked, Date startTime) {
        if (tracked.isRunningMarked()) {
            return;
        }
        if (scheduleJobLogSupport.updateJobStatus(
                        tracked.getJob(),
                        Collections.singletonList(JobStatusEnum.SUBMIT_SUCCESS.getCode()),
                        JobStatusEnum.RUNNING,
                        startTime,
                        null)
                > 0) {
            log.info(
                    "实例状态更新为运行中, jobId={}, taskId={}, aid={}, startTime={}",
                    tracked.getJob().getJobId(),
                    tracked.getJob().getTaskId(),
                    tracked.getJob().getAid(),
                    startTime);
        }
        tracked.setRunningMarked(true);
    }

    @Getter
    private static class TrackedJobExecution {
        private final ScheduleJobPojo job;
        private final String applicationId;
        private volatile boolean runningMarked;

        private TrackedJobExecution(ScheduleJobPojo job, String applicationId) {
            this.job = job;
            this.applicationId = applicationId;
            this.runningMarked = false;
        }

        public void setRunningMarked(boolean runningMarked) {
            this.runningMarked = runningMarked;
        }
    }
}
