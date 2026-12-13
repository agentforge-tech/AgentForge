package cloud.changlu.agentforge.service.schedule.dao;

import cloud.changlu.agentforge.service.schedule.common.pager.PageQuery;
import cloud.changlu.agentforge.service.schedule.domain.dto.AgentTaskCountDto;
import cloud.changlu.agentforge.service.schedule.domain.pojo.AiAgentTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.query.ScheduleTaskQuery;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AiAgentTaskShadeMapper {

    int insert(AiAgentTaskShadePojo pojo);

    int insertBatch(@Param("list") List<AiAgentTaskShadePojo> list);

    int updateById(AiAgentTaskShadePojo pojo);

    AiAgentTaskShadePojo selectById(@Param("id") Long id);

    List<AiAgentTaskShadePojo> selectList(AiAgentTaskShadePojo query);

    Integer getPageCount(@Param("model") ScheduleTaskQuery query);

    List<AiAgentTaskShadePojo> selectPageList(PageQuery<ScheduleTaskQuery> pageQuery);

    int deleteById(@Param("id") Long id);

    /** Agent 被真正删除时，批量逻辑删除其名下的 Agent 任务。 */
    int deleteByAid(@Param("aid") String aid);

    int countByAid(@Param("aid") String aid);

    List<AgentTaskCountDto> countByAidList(@Param("aids") List<String> aids);
}
