package cloud.changlu.agentforge.service.schedule.service;

import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskPageReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskSubmitReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;

import java.util.List;

public interface IScheduleTaskShadeService {

    /** 按提交请求克隆生效周期任务；请求结构由调用方组装，Service 不再以裸 taskId 自行拼装。 */
    int submitTask(ScheduleTaskSubmitReq req);

    PageResult<List<ScheduleTaskVo>> pageTasks(ScheduleTaskPageReq req);

    int offlineTask(Long id);

    int updateScheduleTypeByAgentTaskId(Long agentTaskId, Integer scheduleType);

    void deleteByAgentTaskId(Long agentTaskId);

    /** Agent 被真正删除时，统一逻辑删除该 Agent 下的周期任务与周期实例。 */
    void deleteByAid(String aid);
}
