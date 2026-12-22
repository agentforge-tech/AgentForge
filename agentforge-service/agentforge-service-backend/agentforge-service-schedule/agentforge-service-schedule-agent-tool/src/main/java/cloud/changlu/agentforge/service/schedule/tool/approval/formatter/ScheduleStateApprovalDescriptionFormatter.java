package cloud.changlu.agentforge.service.schedule.tool.approval.formatter;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;

import java.util.Map;

/** 冻结/恢复审批：展示真实任务名称、当前状态及操作影响。 */
public class ScheduleStateApprovalDescriptionFormatter
        extends AbstractScheduleApprovalDescriptionFormatter {
    public ScheduleStateApprovalDescriptionFormatter(ScheduleApprovalDescriptionSupport support) {
        super(support);
    }

    @Override
    public String toolName() {
        return "set_schedule_task_state";
    }

    @Override
    public ToolApprovalDescription format(ToolApprovalDescriptionContext context) {
        Map<String, Object> args = context.getArguments();
        ScheduleTaskVo task =
                support.task(
                        context.getUserId(), context.getAid(), support.longValue(args, "taskId"));
        boolean enabled = Boolean.TRUE.equals(args.get("enabled"));
        String action = enabled ? "恢复" : "冻结";
        StringBuilder out =
                new StringBuilder("确认")
                        .append(action)
                        .append("定时任务 **“")
                        .append(support.escape(task.getTaskName()))
                        .append("”**。");
        field(out, "状态变化", enabled ? "冻结 → 启用" : "启用 → 冻结");
        field(out, "运行周期", support.describe(task));
        if (enabled && task.getNextExecutionTime() != null)
            field(out, "预计下次执行", support.escape(task.getNextExecutionTime()));
        if (!enabled) out.append("\n\n> 冻结后不会再生成新的运行实例，已有运行中的实例不受影响。");
        return result(out.toString());
    }
}
