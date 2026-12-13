package cloud.changlu.agentforge.service.schedule.core;

import cloud.changlu.agentforge.service.schedule.core.ClientProxy.ClientJobState;
import cloud.changlu.agentforge.service.schedule.core.ClientProxy.ClientSubmitResult;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.domain.vo.JobClient;
import cloud.changlu.agentforge.service.schedule.enums.JobStatusEnum;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleExecutorProvider;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.ScheduleJobRunner;
import cloud.changlu.agentforge.service.schedule.service.support.JobQueueSupport;
import cloud.changlu.agentforge.service.schedule.service.support.ScheduleJobLogSupport;

import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

@Slf4j
public class JobSubmitDealer {

    private static final List<Integer> SUBMIT_FROM_STATUSES =
            Arrays.asList(JobStatusEnum.WAIT_SUBMIT.getCode(), JobStatusEnum.SUBMITTING.getCode());

    private final ClientProxy clientProxy;
    private final JobStatusDealer jobStatusDealer;
    private final ScheduleJobLogSupport scheduleJobLogSupport;
    private final JobQueueSupport jobQueueSupport;
    private final Function<ScheduleJobPojo, JobClient> payloadBuilder;
    private final Function<Integer, ScheduleJobRunner> runnerResolver;
    private final String queueResourceName;

    public JobSubmitDealer(
            String queueResourceName,
            ScheduleExecutorProvider executorProvider,
            ScheduleRuntimeProperties runtimeProperties,
            Function<ScheduleJobPojo, JobClient> payloadBuilder,
            Function<Integer, ScheduleJobRunner> runnerResolver,
            ScheduleJobLogSupport scheduleJobLogSupport,
            JobQueueSupport jobQueueSupport) {
        this.queueResourceName = queueResourceName;
        this.payloadBuilder = payloadBuilder;
        this.clientProxy =
                new ClientProxy(
                        queueResourceName, executorProvider, runtimeProperties, runnerResolver);
        this.scheduleJobLogSupport = scheduleJobLogSupport;
        this.jobQueueSupport = jobQueueSupport;
        this.runnerResolver = runnerResolver;
        this.jobStatusDealer =
                new JobStatusDealer(
                        executorProvider,
                        scheduleJobLogSupport,
                        runtimeProperties,
                        queueResourceName,
                        clientProxy,
                        jobQueueSupport);
    }

    /** 提交结果：受理成功 / 真正失败 / 资源不足（NORESOURCE 挂起）。 */
    public enum SubmitResult {
        SUBMITTED,
        FAILED,
        NO_RESOURCE
    }

    public void shutdown() {
        clientProxy.shutdown();
        jobStatusDealer.shutdown();
    }

    public SubmitResult submitJob(ScheduleJobPojo job) {
        log.info(
                "开始提交实例到执行体系, jobId={}, taskId={}, aid={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid());
        // 执行载荷统一组装（taskType/taskConf 收口），Runner 路由按载荷 taskType 免查库、配置由 Runner 自行解析。
        JobClient jobClient = payloadBuilder.apply(job);
        // 按任务类型路由执行器；未匹配到 Runner 时直接落失败，避免脏数据进入运行线程池。
        ScheduleJobRunner runner =
                jobClient.getTaskType() == null
                        ? null
                        : runnerResolver.apply(jobClient.getTaskType());
        if (runner == null) {
            jobQueueSupport.deleteByJobId(job.getJobId());
            scheduleJobLogSupport.updateJobStatusAndExpandLog(
                    job,
                    SUBMIT_FROM_STATUSES,
                    JobStatusEnum.SUBMIT_FAILED,
                    JobStatusEnum.RUN_FAILED,
                    "暂不支持的任务类型, taskId=" + job.getTaskId(),
                    null,
                    null);
            log.warn(
                    "任务类型无匹配执行器，实例置失败, jobId={}, taskId={}, aid={}",
                    job.getJobId(),
                    job.getTaskId(),
                    job.getAid());
            return SubmitResult.FAILED;
        }
        // 开始提交：WAIT_SUBMIT / SUBMITTING → SUBMITTING
        scheduleJobLogSupport.updateJobStatus(
                job, SUBMIT_FROM_STATUSES, JobStatusEnum.SUBMITTING, null, null);
        try {
            ClientSubmitResult submitResult = clientProxy.submit(jobClient);
            // 资源不足（受理队列满）：按返回 state 判定挂起，status 保持 SUBMITTING，不落失败终态。
            if (ClientJobState.NO_RESOURCE == submitResult.getState()) {
                log.info(
                        "实例提交受理队列已满，转资源不足挂起, jobId={}, taskId={}, aid={}, reason={}",
                        job.getJobId(),
                        job.getTaskId(),
                        job.getAid(),
                        submitResult.getMessage());
                return SubmitResult.NO_RESOURCE;
            }
            String applicationId = submitResult.getApplicationId();
            // 先落 stage=SUBMITTED，再推进 status=SUBMIT_SUCCESS（宕机窗口语义闭环，见设计 4.6）。
            jobQueueSupport.markSubmitted(job, queueResourceName);
            scheduleJobLogSupport.updateApplicationId(job, applicationId);
            int updated =
                    scheduleJobLogSupport.updateJobStatus(
                            job, SUBMIT_FROM_STATUSES, JobStatusEnum.SUBMIT_SUCCESS, null, null);
            if (updated == 0) {
                log.info(
                        "实例提交状态更新失败，跳过后续状态监听注册, jobId={}, taskId={}, aid={}",
                        job.getJobId(),
                        job.getTaskId(),
                        job.getAid());
                return SubmitResult.SUBMITTED;
            }
            jobStatusDealer.registerSubmittedJob(job, applicationId);
            log.info(
                    "实例已受理提交并注册状态监听, jobId={}, taskId={}, aid={}, applicationId={}",
                    job.getJobId(),
                    job.getTaskId(),
                    job.getAid(),
                    applicationId);
            return SubmitResult.SUBMITTED;
        } catch (Exception e) {
            jobQueueSupport.deleteByJobId(job.getJobId());
            scheduleJobLogSupport.updateJobStatusAndExpandLog(
                    job,
                    SUBMIT_FROM_STATUSES,
                    JobStatusEnum.SUBMIT_FAILED,
                    JobStatusEnum.RUN_FAILED,
                    "提交运行线程池失败: " + e.getMessage(),
                    null,
                    null);
            log.error(
                    "实例提交运行线程池失败, jobId={}, taskId={}, aid={}",
                    job.getJobId(),
                    job.getTaskId(),
                    job.getAid(),
                    e);
            return SubmitResult.FAILED;
        }
    }

    public void registerRecoveredJob(ScheduleJobPojo job) {
        log.info(
                "注册启动恢复实例状态监听, jobId={}, taskId={}, aid={}, applicationId={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                job.getApplicationId());
        jobStatusDealer.registerSubmittedJob(job, job.getApplicationId());
    }
}
