package cloud.changlu.agentforge.service.schedule.tool.approval.formatter;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.tool.domain.schedule.ScheduleSpec;

import java.util.Map;

/** 创建任务审批：展示任务内容、可读周期和服务端计算的未来执行时间。 */
public class CreateScheduleApprovalDescriptionFormatter
        extends AbstractScheduleApprovalDescriptionFormatter {
    public CreateScheduleApprovalDescriptionFormatter(ScheduleApprovalDescriptionSupport support) {
        super(support);
    }

    @Override
    public String toolName() {
        return "create_schedule_task";
    }

    @Override
    public ToolApprovalDescription format(ToolApprovalDescriptionContext context) {
        Map<String, Object> args = context.getArguments();
        String name = support.escape(support.text(args, "taskName"));
        ScheduleSpec schedule = support.schedule(args);
        StringBuilder out = new StringBuilder("确认创建定时任务");
        if (name != null) out.append(" **“").append(name).append("”**");
        out.append("。");
        field(out, "执行指令", support.escape(support.text(args, "prompt")));
        field(out, "运行周期", support.describe(schedule));
        Object enabled = args == null ? null : args.get("enabled");
        field(out, "初始状态", Boolean.FALSE.equals(enabled) ? "冻结" : "启用");
        nextExecutions(out, support.nextExecutions(schedule));
        return result(out.toString());
    }
}
