package cloud.changlu.agentforge.service.schedule.agent.tool;

import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskUpsertReq;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleTaskShadeService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Schedule Tool 写操作的事务边界。
 *
 * <p>Tool 和 Facade 都是按会话动态创建的普通对象，直接在它们的方法上添加 {@link Transactional} 不会经过 Spring AOP
 * 代理，因此事务必须收口在这个容器 Bean 中。
 */
@Service
@RequiredArgsConstructor
public class ScheduleToolTransactionService {
    private final IAiAgentTaskShadeService agentTaskService;
    private final IScheduleTaskShadeService taskService;
    private final IScheduleJobService jobService;

    @Transactional(rollbackFor = Exception.class)
    public Long upsertAndSubmit(ScheduleTaskUpsertReq req) {
        Long id = agentTaskService.upsertTask(req);
        // 提交参数由草稿服务封装（含 taskConf），周期任务服务只接收准备好的包装参数。
        taskService.submitTask(agentTaskService.buildSubmitReq(id));
        return id;
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateState(Long taskId, boolean enabled) {
        taskService.updateScheduleTypeByAgentTaskId(taskId, enabled ? 0 : 1);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long taskId) {
        agentTaskService.deleteTask(taskId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void rerun(Long runId) {
        jobService.rerunJob(runId);
    }
}
