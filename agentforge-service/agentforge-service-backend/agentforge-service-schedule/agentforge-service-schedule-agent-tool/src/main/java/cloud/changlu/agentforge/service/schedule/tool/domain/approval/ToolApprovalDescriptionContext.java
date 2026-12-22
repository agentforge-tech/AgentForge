package cloud.changlu.agentforge.service.schedule.tool.domain.approval;

import java.util.Collections;
import java.util.Map;

/** Tool 审批描述器读取的调用上下文。 */
public final class ToolApprovalDescriptionContext {
    private final String toolName;
    private final Map<String, Object> arguments;
    private final Long userId;
    private final String aid;

    private ToolApprovalDescriptionContext(Builder builder) {
        this.toolName = builder.toolName;
        this.arguments = builder.arguments == null ? Collections.emptyMap() : builder.arguments;
        this.userId = builder.userId;
        this.aid = builder.aid;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getToolName() {
        return toolName;
    }

    public Map<String, Object> getArguments() {
        return arguments;
    }

    public Long getUserId() {
        return userId;
    }

    public String getAid() {
        return aid;
    }

    public static final class Builder {
        private String toolName;
        private Map<String, Object> arguments;
        private Long userId;
        private String aid;

        public Builder toolName(String toolName) {
            this.toolName = toolName;
            return this;
        }

        public Builder arguments(Map<String, Object> arguments) {
            this.arguments = arguments;
            return this;
        }

        public Builder userId(Long userId) {
            this.userId = userId;
            return this;
        }

        public Builder aid(String aid) {
            this.aid = aid;
            return this;
        }

        public ToolApprovalDescriptionContext build() {
            return new ToolApprovalDescriptionContext(this);
        }
    }
}
