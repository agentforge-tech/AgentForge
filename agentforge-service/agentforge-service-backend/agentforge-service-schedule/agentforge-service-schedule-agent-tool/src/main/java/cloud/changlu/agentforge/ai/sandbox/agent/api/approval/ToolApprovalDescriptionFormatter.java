package cloud.changlu.agentforge.ai.sandbox.agent.api.approval;

/** Tool 审批描述扩展点。 */
public interface ToolApprovalDescriptionFormatter {
    String toolName();

    ToolApprovalDescription format(ToolApprovalDescriptionContext context);
}
