package cloud.changlu.agentforge.service.schedule.tool.approval.formatter;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;

import java.util.Map;

/** 删除任务审批：展示服务端任务快照和不可逆影响。 */
public class DeleteScheduleApprovalDescriptionFormatter
        extends AbstractScheduleApprovalDescriptionFormatter {
    public DeleteScheduleApprovalDescriptionFormatter(ScheduleApprovalDescriptionSupport support) {
        super(support);
    }

    @Override
    public String toolName() {
        return "delete_schedule_task";
    }

    @Override
    public ToolApprovalDescription format(ToolApprovalDescriptionContext context) {
        Map<String, Object> args = context.getArguments();
        ScheduleTaskVo task =
                support.task(
                        context.getUserId(), context.getAid(), support.longValue(args, "taskId"));
        StringBuilder out =
                new StringBuilder("确认删除定时任务 **“")
                        .append(support.escape(task.getTaskName()))
                        .append("”**。");
        field(out, "运行周期", support.describe(task));
        out.append("\n\n> 删除后无法恢复，后续调度将被取消。");
        return result(out.toString());
    }
}
