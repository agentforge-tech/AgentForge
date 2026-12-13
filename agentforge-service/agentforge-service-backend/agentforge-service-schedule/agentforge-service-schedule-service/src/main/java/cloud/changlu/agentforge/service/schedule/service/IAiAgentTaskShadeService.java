package cloud.changlu.agentforge.service.schedule.service;

import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskPageReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskSubmitReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskUpsertReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;

import java.util.List;

public interface IAiAgentTaskShadeService {

    Long upsertTask(ScheduleTaskUpsertReq req);

    PageResult<List<ScheduleTaskVo>> pageTasks(ScheduleTaskPageReq req);

    void deleteTask(Long id);

    /** 按草稿 ID 准备提交包装参数：组装为完整的提交请求对象（含 taskConf）， 供调用方直接交由周期任务服务提交生效。 */
    ScheduleTaskSubmitReq buildSubmitReq(Long taskId);

    /** Agent 被真正删除时，统一逻辑删除该 Agent 下的 Agent 任务， 并级联删除其关联的周期任务与周期实例。 */
    void deleteByAid(String aid);
}
