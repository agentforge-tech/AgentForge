package cloud.changlu.agentforge.service.schedule.tool;

import cloud.changlu.agentforge.model.tool.P;
import cloud.changlu.agentforge.model.tool.Tool;
import cloud.changlu.agentforge.service.schedule.tool.domain.schedule.ScheduleSpec;
import cloud.changlu.agentforge.service.schedule.tool.exception.ScheduleToolException;
import cloud.changlu.agentforge.service.schedule.tool.spi.ScheduleToolPrincipal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 面向大模型暴露的定时任务 Tool 集合（AgentForge 原生 {@code @Tool} 版本，兼容 JDK8）。
 *
 * <p>本类只负责稳定的 Tool 名称、参数 Schema 和面向模型的语义说明，不直接访问数据库，所有业务执行委托给
 * {@link ScheduleToolFacade}。模型参数中有意不提供 {@code aid/userId}，目标身份由 Facade 绑定的服务端可信上下文确定。
 *
 * <p>周期参数采用扁平字段（而非嵌套 DTO）：AgentForge {@code DefaultToolExecutor} 只对基础类型/集合做绑定，
 * 嵌套 POJO 参数不会被反序列化，因此这里把 ONCE/DAILY/WEEKLY/MONTHLY/CRON 的字段平铺后再组装为
 * {@link ScheduleSpec}。
 */
public class ScheduleManagementTool {
    private final ScheduleToolFacade facade;
    private final ScheduleToolPrincipal principal;
    private final ObjectMapper objectMapper;

    public ScheduleManagementTool(
            ScheduleToolFacade facade, ScheduleToolPrincipal principal, ObjectMapper objectMapper) {
        this.facade = facade;
        this.principal = principal;
        this.objectMapper = objectMapper;
    }

    /** 按名称和分页条件查询当前 Agent 的任务，通常用于写操作前解析唯一 taskId 和版本。 */
    @Tool(
            name = "list_schedule_tasks",
            value =
                    "List scheduled tasks belonging to the current agent. Use this first to resolve names to unique task ids.")
    public String listTasks(
            @P(name = "taskName", value = "Optional task name filter", required = false)
                    String taskName,
            @P(name = "page", value = "Page number", required = false) Integer page,
            @P(name = "pageSize", value = "Page size, at most 50", required = false)
                    Integer pageSize) {
        return call(() -> facade.listTasks(taskName, page, pageSize));
    }

    /** 创建任务；含糊的时间或缺失的执行指令必须先通过 ask_user 补齐。 */
    @Tool(
            name = "create_schedule_task",
            value =
                    "Create and activate a scheduled task. Ask the user to clarify ambiguous times before calling. "
                            + "Provide scheduleType plus only the fields required by that type.")
    public String create(
            @P(name = "taskName", value = "Task name", required = true) String taskName,
            @P(name = "prompt", value = "Instruction executed on every run", required = true)
                    String prompt,
            @P(
                            name = "scheduleType",
                            value = "ONCE, DAILY, WEEKLY, MONTHLY, or CRON",
                            required = true)
                    String scheduleType,
            @P(
                            name = "dateTime",
                            value = "ONCE only: ISO-8601 local date-time, e.g. 2026-08-28T09:00:00",
                            required = false)
                    String dateTime,
            @P(
                            name = "time",
                            value = "DAILY/WEEKLY/MONTHLY only: local time HH:mm, e.g. 09:00",
                            required = false)
                    String time,
            @P(
                            name = "weekdays",
                            value = "WEEKLY only: comma-separated 1..7 where 1=Monday and 7=Sunday, e.g. 1,3,5",
                            required = false)
                    String weekdays,
            @P(name = "dayOfMonth", value = "MONTHLY only: day of month 1..31", required = false)
                    Integer dayOfMonth,
            @P(
                            name = "cronExpression",
                            value =
                                    "CRON only: Spring six-field cron expression, minimum interval 5 minutes",
                            required = false)
                    String cronExpression,
            @P(name = "enabled", value = "Whether the task is enabled; default true", required = false)
                    Boolean enabled) {
        ScheduleSpec schedule =
                spec(scheduleType, dateTime, time, weekdays, dayOfMonth, cronExpression);
        return call(() -> facade.create(taskName, prompt, schedule, enabled));
    }

    /** PATCH 更新唯一任务；expectedModifyTime 必须来自最近一次任务查询。 */
    @Tool(
            name = "update_schedule_task",
            value =
                    "Patch and reactivate one scheduled task. First query it and pass its modifyTime for optimistic locking. "
                            + "Omit scheduleType to keep the current schedule.")
    public String update(
            @P(name = "taskId", value = "Unique agent task id", required = true) Long taskId,
            @P(name = "taskName", value = "New name; omit to retain", required = false)
                    String taskName,
            @P(name = "prompt", value = "New instruction; omit to retain", required = false)
                    String prompt,
            @P(name = "scheduleType", value = "ONCE, DAILY, WEEKLY, MONTHLY, or CRON; omit to retain", required = false)
                    String scheduleType,
            @P(name = "dateTime", value = "ONCE only: ISO-8601 local date-time", required = false)
                    String dateTime,
            @P(name = "time", value = "DAILY/WEEKLY/MONTHLY only: HH:mm", required = false)
                    String time,
            @P(name = "weekdays", value = "WEEKLY only: comma-separated 1..7", required = false)
                    String weekdays,
            @P(name = "dayOfMonth", value = "MONTHLY only: 1..31", required = false)
                    Integer dayOfMonth,
            @P(name = "cronExpression", value = "CRON only: Spring six-field cron", required = false)
                    String cronExpression,
            @P(name = "expectedModifyTime", value = "modifyTime returned by list_schedule_tasks", required = true)
                    String expectedModifyTime) {
        ScheduleSpec schedule =
                isText(scheduleType)
                        ? spec(scheduleType, dateTime, time, weekdays, dayOfMonth, cronExpression)
                        : null;
        return call(
                () -> facade.update(taskId, taskName, prompt, schedule, expectedModifyTime));
    }

    /** 冻结或恢复任务；执行前由统一审批卡展示本次状态变化。 */
    @Tool(
            name = "set_schedule_task_state",
            value = "Freeze or resume one scheduled task after querying its current version.")
    public String state(
            @P(name = "taskId", value = "Unique agent task id", required = true) Long taskId,
            @P(name = "enabled", value = "true to resume, false to freeze", required = true)
                    Boolean enabled,
            @P(name = "expectedModifyTime", value = "modifyTime returned by list_schedule_tasks", required = true)
                    String expectedModifyTime) {
        return call(() -> facade.setState(taskId, enabled, expectedModifyTime));
    }

    /** 删除唯一任务；属于不可逆高风险操作，必须使用最新版本并经过审批。 */
    @Tool(
            name = "delete_schedule_task",
            value = "Permanently delete one scheduled task after querying its current version.")
    public String delete(
            @P(name = "taskId", value = "Unique agent task id", required = true) Long taskId,
            @P(name = "expectedModifyTime", value = "modifyTime returned by list_schedule_tasks", required = true)
                    String expectedModifyTime) {
        return call(() -> facade.delete(taskId, expectedModifyTime));
    }

    /** 查询任务运行实例；时间过滤参数沿用现有调度服务的 yyyyMMddHHmmss 格式。 */
    @Tool(
            name = "list_schedule_runs",
            value = "List runs of a task belonging to the current agent. Times use yyyyMMddHHmmss.")
    public String runs(
            @P(name = "taskId", value = "Unique agent task id", required = true) Long taskId,
            @P(name = "statuses", value = "Optional run status codes", required = false)
                    List<Integer> statuses,
            @P(name = "startCycTime", value = "Optional start cycle time", required = false)
                    String startCycTime,
            @P(name = "endCycTime", value = "Optional end cycle time", required = false)
                    String endCycTime,
            @P(name = "page", value = "Page number", required = false) Integer page,
            @P(name = "pageSize", value = "Page size, at most 50", required = false)
                    Integer pageSize) {
        return call(
                () -> facade.listRuns(taskId, statuses, startCycTime, endCycTime, page, pageSize));
    }

    /** 异步提交实例重跑，不在 Tool 调用内长轮询等待最终结果。 */
    @Tool(
            name = "rerun_schedule_run",
            value =
                    "Submit an eligible schedule run for asynchronous rerun. Submission does not mean completion.")
    public String rerun(
            @P(name = "runId", value = "Unique run database id from list_schedule_runs", required = true)
                    Long runId) {
        return call(() -> facade.rerun(runId));
    }

    /** 按 jobId 查询运行输出；Facade 会校验实例归属并限制返回长度。 */
    @Tool(
            name = "get_schedule_run_result",
            value = "Get the bounded output of a schedule run by jobId.")
    public String result(
            @P(name = "jobId", value = "jobId from list_schedule_runs", required = true)
                    String jobId) {
        return call(() -> facade.result(jobId));
    }

    /**
     * 统一执行并序列化结果：查询/写操作都以 JSON 字符串返回给模型，避免暴露内部 Map 对象。
     */
    private String call(Supplier<Object> action) {
        Object result = principal.call(facade.trustedUserId(), action);
        if (result == null) {
            return "{}";
        }
        if (result instanceof String) {
            return (String) result;
        }
        try {
            return objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException e) {
            throw new ScheduleToolException("TOOL_RESULT_SERIALIZE_FAILED: 结果序列化失败", e);
        }
    }

    private static ScheduleSpec spec(
            String type,
            String dateTime,
            String time,
            String weekdays,
            Integer dayOfMonth,
            String cronExpression) {
        ScheduleSpec spec = new ScheduleSpec();
        spec.setType(type);
        spec.setDateTime(dateTime);
        spec.setTime(time);
        spec.setWeekdays(parseWeekdays(weekdays));
        spec.setDayOfMonth(dayOfMonth);
        spec.setCronExpression(cronExpression);
        return spec;
    }

    private static List<Integer> parseWeekdays(String text) {
        if (!isText(text)) {
            return null;
        }
        List<Integer> values = new ArrayList<Integer>();
        String[] parts = text.split(",");
        for (String part : parts) {
            String trimmed = part == null ? "" : part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                values.add(Integer.valueOf(trimmed));
            } catch (NumberFormatException ignored) {
                // 非法输入交由 ScheduleExpressionCompiler 做统一校验并返回 INVALID_SCHEDULE。
            }
        }
        return values.isEmpty() ? null : values;
    }

    private static boolean isText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
