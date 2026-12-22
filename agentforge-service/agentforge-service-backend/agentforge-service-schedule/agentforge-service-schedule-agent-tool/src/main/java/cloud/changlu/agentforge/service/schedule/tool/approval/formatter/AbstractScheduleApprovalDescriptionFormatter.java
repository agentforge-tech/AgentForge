package cloud.changlu.agentforge.service.schedule.tool.approval.formatter;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.spi.ToolApprovalDescriptionFormatter;

import java.util.List;

abstract class AbstractScheduleApprovalDescriptionFormatter
        implements ToolApprovalDescriptionFormatter {
    protected final ScheduleApprovalDescriptionSupport support;

    protected AbstractScheduleApprovalDescriptionFormatter(
            ScheduleApprovalDescriptionSupport support) {
        this.support = support;
    }

    protected ToolApprovalDescription result(String markdown) {
        return ToolApprovalDescription.builder().reasonMarkdown(markdown).build();
    }

    protected void field(StringBuilder out, String label, String value) {
        if (value == null || value.trim().isEmpty()) return;
        // 所有字段保持在同一个 Markdown 列表中，避免每项都被渲染成大间距独立块。
        out.append(out.indexOf("\n\n- ") < 0 ? "\n\n- " : "\n- ")
                .append(label)
                .append("：")
                .append(value);
    }

    protected void nextExecutions(StringBuilder out, List<String> values) {
        if (values == null || values.isEmpty()) return;
        field(out, values.size() == 1 ? "下次执行" : "未来执行", String.join("、", values));
    }
}
