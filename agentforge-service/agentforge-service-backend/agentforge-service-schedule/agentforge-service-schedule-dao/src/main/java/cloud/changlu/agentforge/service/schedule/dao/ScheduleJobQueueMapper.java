package cloud.changlu.agentforge.service.schedule.dao;

import cloud.changlu.agentforge.service.schedule.common.pager.PageQuery;
import cloud.changlu.agentforge.service.schedule.domain.dto.ScheduleJobQueueSummaryDto;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobQueuePojo;
import cloud.changlu.agentforge.service.schedule.domain.query.ScheduleJobQueueQuery;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * schedule_job_queue 任务实例队列表 Mapper：内存资源队列的 DB 影子记录。
 *
 * <p>管道出口（提交失败/运行终态/宕机判定）走 {@link #deleteByJobId(String)} 物理删除；仅 Agent/任务级联清理 走 {@link
 * #deleteByAid(String)} / {@link #deleteByTaskId(Long)} 逻辑删除。
 */
@Mapper
public interface ScheduleJobQueueMapper {

    /** dispatch 落库（stage=DB）；MySQL INSERT IGNORE / SQLite INSERT OR IGNORE，唯一键冲突返回 0 即跳过。 */
    int insertIgnore(ScheduleJobQueuePojo pojo);

    ScheduleJobQueuePojo selectByJobId(@Param("jobId") String jobId);

    /** stage 流转（DB→INQUEUE→SUBMITTED 等），带 from 条件防并发跳变。 */
    int updateStageCas(
            @Param("jobId") String jobId,
            @Param("fromStages") List<Integer> fromStages,
            @Param("toStage") Integer toStage);

    /** 队满/资源不足的重试计数与下次重试时间。 */
    int updateRetry(
            @Param("jobId") String jobId,
            @Param("retryCount") Integer retryCount,
            @Param("nextRetryTime") Date nextRetryTime);

    /** 捞取到期重试记录（多节点化时启用 DB 轮询式延迟调度；初版内存 DelayQueue 承担）。 */
    List<ScheduleJobQueuePojo> selectRetryDue(
            @Param("stage") Integer stage, @Param("nextRetryTime") Date nextRetryTime);

    /**
     * 捞取指定阶段且已到期的待拉起记录：DB(0) 用于重新入队，NORESOURCE(3) 用于专用单线程直接重提交。
     *
     * <p>仅取 {@code next_retry_time} 非空且到期的记录（溢出落库时已写入下次时间），按到期时间升序、 配合 {@code
     * idx_schedule_job_queue_next_retry} 索引分批拉起，避免全表扫描。
     */
    List<ScheduleJobQueuePojo> selectDueForRescan(
            @Param("stages") List<Integer> stages,
            @Param("now") Date now,
            @Param("limit") Integer limit);

    /** 管道出口物理删除（提交失败/运行终态/宕机判定）。 */
    int deleteByJobId(@Param("jobId") String jobId);

    /** Agent 级联清理（逻辑删除）。 */
    int deleteByAid(@Param("aid") String aid);

    /** 任务级联清理（逻辑删除）。 */
    int deleteByTaskId(@Param("taskId") Long taskId);

    /** 启动恢复全量拉取（按 queue_resource_name 排序）。 */
    List<ScheduleJobQueuePojo> selectAllValid();

    /** 资源队列深度统计（观测/限流）。 */
    int countByResourceAndStages(
            @Param("queueResourceName") String queueResourceName,
            @Param("stages") List<Integer> stages);

    /** 队列表分页总数。 */
    Integer getPageCount(@Param("model") ScheduleJobQueueQuery query);

    /** 队列表分页查询。 */
    List<ScheduleJobQueuePojo> selectPageList(PageQuery<ScheduleJobQueueQuery> pageQuery);

    /** 按资源队列分组统计各阶段数量。 */
    List<ScheduleJobQueueSummaryDto> selectSummary(@Param("model") ScheduleJobQueueQuery query);
}
