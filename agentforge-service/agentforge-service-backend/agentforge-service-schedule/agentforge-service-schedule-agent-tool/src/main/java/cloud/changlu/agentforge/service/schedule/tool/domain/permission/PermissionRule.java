package cloud.changlu.agentforge.service.schedule.tool.domain.permission;

import cloud.changlu.agentforge.service.schedule.tool.domain.permission.PermissionBehavior;

/** 调度能力对宿主权限系统暴露的轻量规则对象。 */
public final class PermissionRule {
    private final String toolName;
    private final String ruleContent;
    private final PermissionBehavior behavior;
    private final String source;
    private final String description;

    private PermissionRule(Builder builder) {
        this.toolName = builder.toolName;
        this.ruleContent = builder.ruleContent;
        this.behavior = builder.behavior;
        this.source = builder.source;
        this.description = builder.description;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getToolName() {
        return toolName;
    }

    public String getRuleContent() {
        return ruleContent;
    }

    public PermissionBehavior getBehavior() {
        return behavior;
    }

    public String getSource() {
        return source;
    }

    public String getDescription() {
        return description;
    }

    public static final class Builder {
        private String toolName;
        private String ruleContent;
        private PermissionBehavior behavior;
        private String source;
        private String description;

        public Builder toolName(String toolName) {
            this.toolName = toolName;
            return this;
        }

        public Builder ruleContent(String ruleContent) {
            this.ruleContent = ruleContent;
            return this;
        }

        public Builder behavior(PermissionBehavior behavior) {
            this.behavior = behavior;
            return this;
        }

        public Builder source(String source) {
            this.source = source;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public PermissionRule build() {
            return new PermissionRule(this);
        }
    }
}
