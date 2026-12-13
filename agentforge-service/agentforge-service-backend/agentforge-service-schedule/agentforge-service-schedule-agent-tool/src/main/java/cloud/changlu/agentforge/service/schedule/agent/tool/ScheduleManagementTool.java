package cloud.changlu.agentforge.service.schedule.agent.tool;

import cloud.changlu.agentforge.service.schedule.agent.context.ScheduleToolPrincipal;
import cloud.changlu.agentforge.service.schedule.agent.tool.dto.ScheduleSpec;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import lombok.RequiredArgsConstructor;

import java.util.List;

/**
 * 面向大模型暴露的定时任务 Tool 集合。
 *
 * <p>本类只负责稳定的 Tool 名称、参数 Schema 和面向模型的语义说明，不直接访问数据库， 所有业务执行委托给 {@link
 * ScheduleToolFacade}。模型参数中有意不提供 {@code aid/userId}， 目标身份由 Facade 绑定的服务端可信上下文确定。
 *
 * <p>任务名称存在歧义或时间表达不明确时，模型应先查询并通过 {@code ask_user} 澄清； 写 Tool 的允许/拒绝由统一权限系统处理，本类不重复实现确认交互。
 */
@RequiredArgsConstructor
public class ScheduleManagementTool {
    private final ScheduleToolFacade facade;
    private final ScheduleToolPrincipal principal;

    /** 按名称和分页条件查询当前 Agent 的任务，通常用于写操作前解析唯一 taskId 和版本。 */
    @Tool(
            name = "list_schedule_tasks",
            value =
                    "List scheduled tasks belonging to the current agent. Use this first to resolve names to unique task ids.")
    public Object listTasks(
            @P(value = "Optional task name filter", required = false) String taskName,
            @P(value = "Page number", required = false) Integer page,
            @P(value = "Page size, at most 50", required = false) Integer pageSize) {
        return call(() -> facade.listTasks(taskName, page, pageSize));
    }

    /** 创建任务；含糊的时间或缺失的执行指令必须先通过 ask_user 补齐。 */
    @Tool(
            name = "create_schedule_task",
            value =
                    "Create and activate a scheduled task. Ask the user to clarify ambiguous times before calling.")
    public Object create(
            @P(value = "Task name", required = true) String taskName,
            @P(value = "Instruction executed on every run", required = true) String prompt,
            @P(
                            value =
                                    "Constrained ONCE, DAILY, WEEKLY, MONTHLY, or explicit custom CRON schedule",
                            required = true)
                    ScheduleSpec schedule,
            @P(value = "Whether the task is enabled", required = false) Boolean enabled) {
        return call(() -> facade.create(taskName, prompt, schedule, enabled));
    }

    /** PATCH 更新唯一任务；expectedModifyTime 必须来自最近一次任务查询。 */
    @Tool(
            name = "update_schedule_task",
            value =
                    "Patch and reactivate one scheduled task. First query it and pass its modifyTime for optimistic locking.")
    public Object update(
            @P(value = "Unique agent task id", required = true) Long taskId,
            @P(value = "New name; omit to retain", required = false) String taskName,
            @P(value = "New instruction; omit to retain", required = false) String prompt,
            @P(value = "New schedule; omit to retain", required = false) ScheduleSpec schedule,
            @P(value = "modifyTime returned by list_schedule_tasks", required = true)
                    String expectedModifyTime) {
        return call(() -> facade.update(taskId, taskName, prompt, schedule, expectedModifyTime));
    }

    /** 冻结或恢复任务；执行前由统一审批卡展示本次状态变化。 */
    @Tool(
            name = "set_schedule_task_state",
            value = "Freeze or resume one scheduled task after querying its current version.")
    public Object state(
            @P(value = "Unique agent task id", required = true) Long taskId,
            @P(value = "true to resume, false to freeze", required = true) Boolean enabled,
            @P(value = "modifyTime returned by list_schedule_tasks", required = true)
                    String expectedModifyTime) {
        return call(() -> facade.setState(taskId, enabled, expectedModifyTime));
    }

    /** 删除唯一任务；属于不可逆高风险操作，必须使用最新版本并经过审批。 */
    @Tool(
            name = "delete_schedule_task",
            value = "Permanently delete one scheduled task after querying its current version.")
    public Object delete(
            @P(value = "Unique agent task id", required = true) Long taskId,
            @P(value = "modifyTime returned by list_schedule_tasks", required = true)
                    String expectedModifyTime) {
        return call(() -> facade.delete(taskId, expectedModifyTime));
    }

    /** 查询任务运行实例；时间过滤参数沿用现有调度服务的 yyyyMMddHHmmss 格式。 */
    @Tool(
            name = "list_schedule_runs",
            value = "List runs of a task belonging to the current agent. Times use yyyyMMddHHmmss.")
    public Object runs(
            @P(value = "Unique agent task id", required = true) Long taskId,
            @P(value = "Optional run status codes", required = false) List<Integer> statuses,
            @P(value = "Optional start cycle time", required = false) String startCycTime,
            @P(value = "Optional end cycle time", required = false) String endCycTime,
            @P(value = "Page number", required = false) Integer page,
            @P(value = "Page size, at most 50", required = false) Integer pageSize) {
        return call(
                () -> facade.listRuns(taskId, statuses, startCycTime, endCycTime, page, pageSize));
    }

    /** 异步提交实例重跑，不在 Tool 调用内长轮询等待最终结果。 */
    @Tool(
            name = "rerun_schedule_run",
            value =
                    "Submit an eligible schedule run for asynchronous rerun. Submission does not mean completion.")
    public Object rerun(
            @P(value = "Unique run database id from list_schedule_runs", required = true)
                    Long runId) {
        return call(() -> facade.rerun(runId));
    }

    /** 按 jobId 查询运行输出；Facade 会校验实例归属并限制返回长度。 */
    @Tool(
            name = "get_schedule_run_result",
            value = "Get the bounded output of a schedule run by jobId.")
    public Object result(
            @P(value = "jobId from list_schedule_runs", required = true) String jobId) {
        return call(() -> facade.result(jobId));
    }

    private Object call(java.util.function.Supplier<Object> action) {
        return principal.call(facade.trustedUserId(), action);
    }
}
