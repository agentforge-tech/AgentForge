package cloud.changlu.agentforge.service.schedule.service.support;

import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobQueueMapper;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobQueuePojo;
import cloud.changlu.agentforge.service.schedule.enums.JobQueueStageEnum;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * schedule_job_queue 操作收口：内存资源队列“溢出/提交”维度的 DB 记录。
 *
 * <p>记录时机：
 *
 * <ul>
 *   <li>成功进入内存队列 → 落/推进 {@code INQUEUE(1)}，后续阶段流转在唯一 job_id 记录上更新；
 *   <li>入队失败且内存延迟队列已满 → 落 {@code DB(0)} 待入队，等 DB 轮询拉起；
 *   <li>提交资源不足且内存延迟队列已满 → 落 {@code NORESOURCE(3)}，由专用单线程直接重提交；
 *   <li>提交受理成功 → 推进为 {@code SUBMITTED(2)}，用于宕机判定与运行观测；
 *   <li>运行终态/宕机/提交真正失败 → 物理删除。
 * </ul>
 */
@Component
@Slf4j
public class JobQueueSupport {

    /** 常规阶段流转来源：DB/NORESOURCE/INQUEUE 之间可互相推进。 */
    private static final List<Integer> STAGE_FLOW_FROM =
            Arrays.asList(
                    JobQueueStageEnum.DB.getCode(),
                    JobQueueStageEnum.INQUEUE.getCode(),
                    JobQueueStageEnum.NORESOURCE.getCode());

    /** INQUEUE 只能从待拉起状态推进，避免把已提交(SUBMITTED)记录回退。 */
    private static final List<Integer> INQUEUE_FROM =
            Arrays.asList(JobQueueStageEnum.DB.getCode(), JobQueueStageEnum.NORESOURCE.getCode());

    @Autowired private ScheduleJobQueueMapper scheduleJobQueueMapper;

    /**
     * 通用队列阶段落库：同一 {@code job_id} 仅保留一条记录。
     *
     * <p>记录已存在且 stage 命中来源集合时原地推进；不存在则插入一条目标 stage 记录；若存在但未命中来源集合（例如已是
     * SUBMITTED）则不回退，仅在带重试信息时刷新重试进度。
     */
    public void markStage(
            ScheduleJobPojo job,
            String queueResourceName,
            JobQueueStageEnum stage,
            int retryCount,
            Date nextRetryTime) {
        int updated =
                scheduleJobQueueMapper.updateStageCas(
                        job.getJobId(), fromStages(stage), stage.getCode());
        if (updated > 0) {
            if (nextRetryTime != null) {
                scheduleJobQueueMapper.updateRetry(job.getJobId(), retryCount, nextRetryTime);
            }
            return;
        }
        ScheduleJobQueuePojo pojo =
                ScheduleJobQueuePojo.builder()
                        .jobId(job.getJobId())
                        .queueResourceName(queueResourceName)
                        .taskId(job.getTaskId())
                        .aid(job.getAid())
                        .stage(stage.getCode())
                        .retryCount(retryCount)
                        .nextRetryTime(nextRetryTime)
                        .isDeleted(0)
                        .build();
        if (scheduleJobQueueMapper.insertIgnore(pojo) == 0 && nextRetryTime != null) {
            // 记录已存在但 stage 未命中来源集合：不覆盖阶段，仅刷新重试进度。
            scheduleJobQueueMapper.updateRetry(job.getJobId(), retryCount, nextRetryTime);
        }
    }

    /** 目标阶段的合法来源集合。 */
    private List<Integer> fromStages(JobQueueStageEnum stage) {
        return JobQueueStageEnum.INQUEUE == stage ? INQUEUE_FROM : STAGE_FLOW_FROM;
    }

    /** 落库待入队：入队失败且内存延迟队列已满时调用。 */
    public void markDb(
            ScheduleJobPojo job, String queueResourceName, int retryCount, Date nextRetryTime) {
        log.info(
                "队列阶段落库-已落库待入队, jobId={}, taskId={}, aid={}, queueResourceName={}, retryCount={}, nextRetryTime={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName,
                retryCount,
                nextRetryTime);
        markStage(job, queueResourceName, JobQueueStageEnum.DB, retryCount, nextRetryTime);
    }

    /** 成功进入内存队列：落/推进 {@code INQUEUE(1)}。 */
    public void markInQueue(ScheduleJobPojo job, String queueResourceName) {
        log.info(
                "队列阶段落库-内存队列中, jobId={}, taskId={}, aid={}, queueResourceName={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName);
        markStage(job, queueResourceName, JobQueueStageEnum.INQUEUE, 0, null);
    }

    /** 提交受理成功：落/推进 {@code SUBMITTED(2)}。 */
    public void markSubmitted(ScheduleJobPojo job, String queueResourceName) {
        log.info(
                "队列阶段落库-已提交执行, jobId={}, taskId={}, aid={}, queueResourceName={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName);
        markStage(job, queueResourceName, JobQueueStageEnum.SUBMITTED, 0, null);
    }

    /** 提交资源不足待重试：落/推进 {@code NORESOURCE(3)}。 */
    public void markNoResource(
            ScheduleJobPojo job, String queueResourceName, int retryCount, Date nextRetryTime) {
        log.info(
                "队列阶段落库-资源不足待重试, jobId={}, taskId={}, aid={}, queueResourceName={}, retryCount={}, nextRetryTime={}",
                job.getJobId(),
                job.getTaskId(),
                job.getAid(),
                queueResourceName,
                retryCount,
                nextRetryTime);
        markStage(job, queueResourceName, JobQueueStageEnum.NORESOURCE, retryCount, nextRetryTime);
    }

    /** 溢出落库记录的重试进度更新（DB 轮询拉起时也复用）。 */
    public void bumpRetry(String jobId, int retryCount, Date nextRetryTime) {
        scheduleJobQueueMapper.updateRetry(jobId, retryCount, nextRetryTime);
    }

    public ScheduleJobQueuePojo getByJobId(String jobId) {
        return scheduleJobQueueMapper.selectByJobId(jobId);
    }

    public void deleteByJobId(String jobId) {
        scheduleJobQueueMapper.deleteByJobId(jobId);
    }

    public void deleteByAid(String aid) {
        scheduleJobQueueMapper.deleteByAid(aid);
    }

    public void deleteByTaskId(Long taskId) {
        scheduleJobQueueMapper.deleteByTaskId(taskId);
    }

    /** DB 轮询：捞取已到期的 DB(0) 溢出落库记录，重新入队。 */
    public List<ScheduleJobQueuePojo> listDueDbForRescan(Date now, Integer limit) {
        return scheduleJobQueueMapper.selectDueForRescan(
                Arrays.asList(JobQueueStageEnum.DB.getCode()), now, limit);
    }

    /** NORESOURCE 专用轮询：捞取已到期的提交资源不足记录，直接重提交（不重新入队）。 */
    public List<ScheduleJobQueuePojo> listDueNoResourceForRescan(Date now, Integer limit) {
        return scheduleJobQueueMapper.selectDueForRescan(
                Arrays.asList(JobQueueStageEnum.NORESOURCE.getCode()), now, limit);
    }

    public List<ScheduleJobQueuePojo> listAllValid() {
        return scheduleJobQueueMapper.selectAllValid();
    }
}
