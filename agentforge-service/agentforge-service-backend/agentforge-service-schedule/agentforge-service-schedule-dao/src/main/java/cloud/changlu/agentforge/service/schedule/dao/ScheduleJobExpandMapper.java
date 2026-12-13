package cloud.changlu.agentforge.service.schedule.dao;

import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobExpandPojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ScheduleJobExpandMapper {

    int insert(ScheduleJobExpandPojo pojo);

    int insertBatch(@Param("list") List<ScheduleJobExpandPojo> list);

    int updateById(ScheduleJobExpandPojo pojo);

    ScheduleJobExpandPojo selectById(@Param("id") Long id);

    List<ScheduleJobExpandPojo> selectList(ScheduleJobExpandPojo query);

    ScheduleJobExpandPojo selectLatestByJobId(@Param("jobId") String jobId);

    int deleteById(@Param("id") Long id);
}
