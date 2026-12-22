package cloud.changlu.agentforge.service.schedule.tool.domain.approval;

/** Tool 审批卡片的 Markdown/HTML 描述。 */
public final class ToolApprovalDescription {
    private final String reasonMarkdown;
    private final String reasonHtml;

    private ToolApprovalDescription(Builder builder) {
        this.reasonMarkdown = builder.reasonMarkdown;
        this.reasonHtml = builder.reasonHtml;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getReasonMarkdown() {
        return reasonMarkdown;
    }

    public String getReasonHtml() {
        return reasonHtml;
    }

    public static final class Builder {
        private String reasonMarkdown;
        private String reasonHtml;

        public Builder reasonMarkdown(String reasonMarkdown) {
            this.reasonMarkdown = reasonMarkdown;
            return this;
        }

        public Builder reasonHtml(String reasonHtml) {
            this.reasonHtml = reasonHtml;
            return this;
        }

        public ToolApprovalDescription build() {
            return new ToolApprovalDescription(this);
        }
    }
}
