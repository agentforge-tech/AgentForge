package cloud.changlu.agentforge.service.schedule.tool.domain.capability;

import cloud.changlu.agentforge.service.schedule.tool.domain.permission.PermissionRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** 调度模块向宿主 Agent 装配 Tool、提示词和权限规则的最小契约，实现标准 {@link AgentCapability}。 */
public final class CapabilityToolAssembly implements AgentCapability {
    private final List<Object> tools;
    private final List<PermissionRule> permissionRules;
    private final Set<String> readOnlyToolNames;
    private final String systemPrompt;

    private CapabilityToolAssembly(Builder builder) {
        this.tools = Collections.unmodifiableList(new ArrayList<>(builder.tools));
        this.permissionRules =
                Collections.unmodifiableList(new ArrayList<>(builder.permissionRules));
        this.readOnlyToolNames = builder.readOnlyToolNames;
        this.systemPrompt = builder.systemPrompt;
    }

    public static Builder builder() {
        return new Builder();
    }

    public List<Object> getTools() {
        return tools;
    }

    public List<PermissionRule> getPermissionRules() {
        return permissionRules;
    }

    public Set<String> getReadOnlyToolNames() {
        return readOnlyToolNames;
    }

    public String getSystemPrompt() {
        return systemPrompt == null ? "" : systemPrompt;
    }

    public static final class Builder {
        private List<?> tools = Collections.emptyList();
        private List<PermissionRule> permissionRules = Collections.emptyList();
        private Set<String> readOnlyToolNames = Collections.emptySet();
        private String systemPrompt;

        public Builder tools(List<?> tools) {
            this.tools = tools == null ? Collections.emptyList() : tools;
            return this;
        }

        public Builder permissionRules(List<PermissionRule> permissionRules) {
            this.permissionRules =
                    permissionRules == null ? Collections.emptyList() : permissionRules;
            return this;
        }

        public Builder readOnlyToolNames(Set<String> readOnlyToolNames) {
            this.readOnlyToolNames =
                    readOnlyToolNames == null ? Collections.emptySet() : readOnlyToolNames;
            return this;
        }

        public Builder systemPrompt(String systemPrompt) {
            this.systemPrompt = systemPrompt;
            return this;
        }

        public CapabilityToolAssembly build() {
            List<Object> normalizedTools = new ArrayList<>();
            normalizedTools.addAll(tools);
            this.tools = normalizedTools;
            return new CapabilityToolAssembly(this);
        }
    }
}
