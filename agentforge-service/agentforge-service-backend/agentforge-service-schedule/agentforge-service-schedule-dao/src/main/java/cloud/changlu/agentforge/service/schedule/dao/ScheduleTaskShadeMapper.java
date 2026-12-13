package cloud.changlu.agentforge.service.schedule.dao;

import cloud.changlu.agentforge.service.schedule.common.pager.PageQuery;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.query.ScheduleTaskQuery;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ScheduleTaskShadeMapper {

    int insert(ScheduleTaskShadePojo pojo);

    int insertBatch(@Param("list") List<ScheduleTaskShadePojo> list);

    int updateById(ScheduleTaskShadePojo pojo);

    ScheduleTaskShadePojo selectById(@Param("id") Long id);

    ScheduleTaskShadePojo selectByTaskId(@Param("taskId") Long taskId);

    List<ScheduleTaskShadePojo> selectList(ScheduleTaskShadePojo query);

    Integer getPageCount(@Param("model") ScheduleTaskQuery query);

    List<ScheduleTaskShadePojo> selectPageList(PageQuery<ScheduleTaskQuery> pageQuery);

    int deleteById(@Param("id") Long id);

    /** Agent 被真正删除时，批量逻辑删除其名下的周期任务。 */
    int deleteByAid(@Param("aid") String aid);
}
