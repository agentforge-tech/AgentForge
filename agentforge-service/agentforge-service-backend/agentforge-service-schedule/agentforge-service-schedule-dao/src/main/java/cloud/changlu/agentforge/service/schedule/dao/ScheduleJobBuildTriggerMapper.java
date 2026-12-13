package cloud.changlu.agentforge.service.schedule.dao;

import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobBuildTriggerPojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

@Mapper
public interface ScheduleJobBuildTriggerMapper {

    int insert(ScheduleJobBuildTriggerPojo pojo);

    int insertBatch(@Param("list") List<ScheduleJobBuildTriggerPojo> list);

    int updateById(ScheduleJobBuildTriggerPojo pojo);

    ScheduleJobBuildTriggerPojo selectById(@Param("id") Long id);

    List<ScheduleJobBuildTriggerPojo> selectList(ScheduleJobBuildTriggerPojo query);

    ScheduleJobBuildTriggerPojo selectLatestByTimeRangeAndStatus(
            @Param("startTime") Date startTime,
            @Param("endTime") Date endTime,
            @Param("buildStatus") Integer buildStatus);

    int deleteById(@Param("id") Long id);
}
