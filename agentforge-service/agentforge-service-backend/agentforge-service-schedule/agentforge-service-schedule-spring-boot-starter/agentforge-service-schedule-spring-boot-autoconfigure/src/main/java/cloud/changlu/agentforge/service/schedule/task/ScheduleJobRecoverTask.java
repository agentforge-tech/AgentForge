package cloud.changlu.agentforge.service.schedule.task;

import cloud.changlu.agentforge.service.schedule.core.JobManager;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobMapper;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobQueuePojo;
import cloud.changlu.agentforge.service.schedule.enums.JobQueueStageEnum;
import cloud.changlu.agentforge.service.schedule.enums.JobStatusEnum;
import cloud.changlu.agentforge.service.schedule.service.support.JobQueueSupport;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import javax.annotation.PostConstruct;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

/**
 * 启动恢复任务：服务异常中断时内存队列（主队列/延迟重试队列）会全部丢失，必须由启动恢复兜底重捞。
 *
 * <p>恢复分两步，均以 jobId 为口径，{@link cloud.changlu.agentforge.service.schedule.core.JobQueueDealer} 内部
 * inFlight 去重避免与分发/DB 轮询重复：
 *
 * <ol>
 *   <li>按 {@code schedule_job_queue} 记录恢复：{@code DB/INQUEUE} 重新入队；{@code NORESOURCE} 由专用单线程直接重提交；
 *       {@code SUBMITTED} 注册状态轮询（重启后 execution 必为 null → 判定服务重启失败）；
 *   <li>全量兜底：{@code schedule_job.status IN (WAIT_SUBMIT, SUBMITTING)} 且 {@code cyc_time <= now}
 *       的实例（在内存队列/延迟重试/提交节点中断，无 DB 记录）重新入队。
 * </ol>
 */
@Slf4j
@Component
public class ScheduleJobRecoverTask implements ApplicationRunner {

    private static final ZoneId DEFAULT_ZONE_ID = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter CYC_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final String MIN_CYC_TIME = "00000000000000";

    @Autowired private ScheduleJobMapper scheduleJobMapper;

    @Autowired private JobQueueSupport jobQueueSupport;

    @Autowired private JobManager jobManager;

    @PostConstruct
    public void init() {
        log.info("ScheduleJobRecoverTask initialized");
    }

    @Override
    public void run(ApplicationArguments args) {
        int recovered = recoverByQueueRecords();
        recovered += recoverPendingInstanceWithoutQueueRecord();
        log.info("启动恢复任务完成, recoveredCount={}", recovered);
    }

    /** 第一步：按 schedule_job_queue 记录恢复（DB/INQUEUE 重新入队；NORESOURCE 直接重提交；SUBMITTED 注册轮询判定宕机）。 */
    private int recoverByQueueRecords() {
        List<ScheduleJobQueuePojo> records = jobQueueSupport.listAllValid();
        if (CollectionUtils.isEmpty(records)) {
            log.info("启动恢复：无 schedule_job_queue 记录需要恢复");
            return 0;
        }
        int recovered = 0;
        for (ScheduleJobQueuePojo record : records) {
            ScheduleJobPojo job = scheduleJobMapper.selectByJobId(record.getJobId());
            if (job == null) {
                log.warn(
                        "启动恢复实例不存在或已删除，清理队列记录, jobId={}, stage={}",
                        record.getJobId(),
                        record.getStage());
                jobQueueSupport.deleteByJobId(record.getJobId());
                continue;
            }
            if (JobQueueStageEnum.SUBMITTED.getCode().equals(record.getStage())) {
                log.info(
                        "恢复实例状态监听, jobId={}, taskId={}, aid={}, stage={}",
                        job.getJobId(),
                        job.getTaskId(),
                        job.getAid(),
                        record.getStage());
                jobManager.registerRecoveredJob(record.getQueueResourceName(), job);
            } else if (JobQueueStageEnum.NORESOURCE.getCode().equals(record.getStage())) {
                log.info(
                        "恢复实例并直接重提交, jobId={}, taskId={}, aid={}, stage={}, retryCount={}",
                        job.getJobId(),
                        job.getTaskId(),
                        job.getAid(),
                        record.getStage(),
                        record.getRetryCount());
                jobManager.resubmitNoResource(
                        record.getQueueResourceName(),
                        job,
                        record.getRetryCount() == null ? 0 : record.getRetryCount());
            } else {
                log.info(
                        "恢复实例到资源队列, jobId={}, taskId={}, aid={}, stage={}, status={}",
                        job.getJobId(),
                        job.getTaskId(),
                        job.getAid(),
                        record.getStage(),
                        job.getStatus());
                jobManager.recoverToQueue(record.getQueueResourceName(), job);
            }
            recovered++;
        }
        return recovered;
    }

    /**
     * 第二步：全量兜底。内存队列中的实例无 schedule_job_queue 记录，异常中断后会“消失”，此处按状态重捞。
     *
     * <p>覆盖 WAIT_SUBMIT（主队列/入队重试队列丢失）与 SUBMITTING（提交节点中断/资源不足重试丢失）， 且仅取已到期（cyc_time <=
     * now）实例，避免提前拉起未来实例；已有 schedule_job_queue 记录的跳过（第一步已处理）。
     */
    private int recoverPendingInstanceWithoutQueueRecord() {
        LocalDateTime now = LocalDateTime.now(DEFAULT_ZONE_ID);
        List<ScheduleJobPojo> pendingJobs =
                scheduleJobMapper.selectDueJobs(
                        MIN_CYC_TIME,
                        now.format(CYC_TIME_FORMATTER),
                        Arrays.asList(
                                JobStatusEnum.WAIT_SUBMIT.getCode(),
                                JobStatusEnum.SUBMITTING.getCode()),
                        null);
        if (CollectionUtils.isEmpty(pendingJobs)) {
            log.info("启动恢复：无待入队/提交中实例需要兜底重捞");
            return 0;
        }
        int recovered = 0;
        for (ScheduleJobPojo job : pendingJobs) {
            if (jobQueueSupport.getByJobId(job.getJobId()) != null) {
                continue;
            }
            log.info(
                    "兜底重捞未提交完成实例, jobId={}, taskId={}, aid={}, status={}",
                    job.getJobId(),
                    job.getTaskId(),
                    job.getAid(),
                    job.getStatus());
            jobManager.recoverToQueue(jobManager.resolveQueueResourceName(job), job);
            recovered++;
        }
        return recovered;
    }
}
