package cloud.changlu.agentforge.service.schedule.dao;

import cloud.changlu.agentforge.service.schedule.common.pager.PageQuery;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.domain.query.ScheduleJobQuery;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

@Mapper
public interface ScheduleJobMapper {

    int insert(ScheduleJobPojo pojo);

    int insertBatch(@Param("list") List<ScheduleJobPojo> list);

    int updateById(ScheduleJobPojo pojo);

    ScheduleJobPojo selectById(@Param("id") Long id);

    ScheduleJobPojo selectByJobId(@Param("jobId") String jobId);

    List<ScheduleJobPojo> selectList(ScheduleJobPojo query);

    Integer getPageCount(@Param("model") ScheduleJobQuery query);

    List<ScheduleJobPojo> selectPageList(PageQuery<ScheduleJobQuery> pageQuery);

    int deleteByTaskIdAndCycTimeRange(
            @Param("taskId") Long taskId,
            @Param("startCycTime") String startCycTime,
            @Param("endCycTime") String endCycTime);

    /** Agent 被真正删除时，逻辑删除该 Agent 下全部周期实例。 */
    int deleteByAid(@Param("aid") String aid);

    List<ScheduleJobPojo> selectDueJobs(
            @Param("startCycTime") String startCycTime,
            @Param("endCycTime") String endCycTime,
            @Param("statuses") List<Integer> statuses,
            @Param("limit") Integer limit);

    List<ScheduleJobPojo> selectByStatuses(@Param("statuses") List<Integer> statuses);

    int updateStatusCas(
            @Param("id") Long id,
            @Param("fromStatuses") List<Integer> fromStatuses,
            @Param("toStatus") Integer toStatus);

    int updateStatusAndTimesCas(
            @Param("id") Long id,
            @Param("fromStatuses") List<Integer> fromStatuses,
            @Param("toStatus") Integer toStatus,
            @Param("execStartTime") Date execStartTime,
            @Param("execEndTime") Date execEndTime);

    int resetForRerun(@Param("id") Long id, @Param("status") Integer status);

    int deleteById(@Param("id") Long id);
}
