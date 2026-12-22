package cloud.changlu.agentforge.service.schedule.tool.approval.formatter;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.tool.domain.schedule.ScheduleSpec;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;

import java.util.List;
import java.util.Map;

/** 更新任务审批：从服务端读取旧快照，只展示本次实际修改的前后值。 */
public class UpdateScheduleApprovalDescriptionFormatter
        extends AbstractScheduleApprovalDescriptionFormatter {
    public UpdateScheduleApprovalDescriptionFormatter(ScheduleApprovalDescriptionSupport support) {
        super(support);
    }

    @Override
    public String toolName() {
        return "update_schedule_task";
    }

    @Override
    public ToolApprovalDescription format(ToolApprovalDescriptionContext context) {
        Map<String, Object> args = context.getArguments();
        ScheduleTaskVo old =
                support.task(
                        context.getUserId(), context.getAid(), support.longValue(args, "taskId"));
        StringBuilder out =
                new StringBuilder("确认修改定时任务 **“")
                        .append(support.escape(old.getTaskName()))
                        .append("”**。");
        StringBuilder html =
                new StringBuilder("<p>确认修改定时任务 <strong>“")
                        .append(support.escapeHtml(old.getTaskName()))
                        .append("”</strong>。</p><ul>");
        String name = support.text(args, "taskName");
        if (name != null) {
            field(out, "任务名称", support.escape(old.getTaskName()) + " → " + support.escape(name));
            diff(html, "任务名称", old.getTaskName(), name);
        }
        String prompt = support.text(args, "prompt");
        if (prompt != null) {
            field(out, "执行指令", support.escape(old.getPointDesc()) + " → " + support.escape(prompt));
            diff(html, "执行指令", old.getPointDesc(), prompt);
        }
        ScheduleSpec schedule = support.schedule(args);
        if (schedule != null) {
            String before = support.describe(old);
            String after = support.describe(schedule);
            field(out, "运行周期", before + " → " + after);
            diff(html, "运行周期", before, after);
            List<String> executions = support.nextExecutions(schedule);
            nextExecutions(out, executions);            if (!executions.isEmpty()) {
                html.append("<li><strong>")
                        .append(executions.size() == 1 ? "下次执行" : "未来执行")
                        .append("：</strong>")
                        .append(support.escapeHtml(String.join("、", executions)))
                        .append("</li>");
            }
        }
        html.append("</ul>");
        return ToolApprovalDescription.builder()
                .reasonMarkdown(out.toString())
                .reasonHtml(html.toString())
                .build();
    }

    private void diff(StringBuilder html, String label, String before, String after) {
        html.append("<li><strong>")
                .append(support.escapeHtml(label))
                .append("：</strong>")
                .append("<p class=\"approval-before\"><strong>修改前：</strong>")
                .append(support.escapeHtml(before))
                .append("</p>")
                .append("<p class=\"approval-after\"><strong>修改后：</strong>")
                .append(support.escapeHtml(after))
                .append("</p></li>");
    }
}
