package cloud.changlu.agentforge.service.schedule.tool.spi;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;

/** Tool 审批描述扩展点。 */
public interface ToolApprovalDescriptionFormatter {
    String toolName();

    ToolApprovalDescription format(ToolApprovalDescriptionContext context);
}
