package cloud.changlu.agentforge.service.schedule.tool.domain.capability;

import cloud.changlu.agentforge.service.schedule.tool.domain.permission.PermissionRule;

import java.util.ArrayList;
import java.util.List;

/**
 * Agent 能力贡献收集器（JDK8，host-neutral）。
 *
 * <p>把各能力模块返回的标准 {@link AgentCapability}（如 {@link CapabilityToolAssembly}）统一收集为三份产物：
 *
 * <ul>
 *   <li>可注册的 Tool Bean 列表（交给宿主的本地工具工厂）
 *   <li>追加到 system prompt 的说明片段
 *   <li>交给宿主权限模块的工具权限规则
 * </ul>
 *
 * <p>后续接入新的能力模块时，只需实现 {@link AgentCapability} 后调用 {@link #add(AgentCapability)} 或
 * {@link #collect(AgentCapability...)}，无需在运行时装配代码里分别处理三类产物。
 */
public final class AgentCapabilityContribution {

    private final List<Object> tools = new ArrayList<Object>();
    private final List<PermissionRule> permissionRules = new ArrayList<PermissionRule>();
    private final StringBuilder systemPrompt = new StringBuilder();

    public static AgentCapabilityContribution collect(AgentCapability... capabilities) {
        AgentCapabilityContribution contribution = new AgentCapabilityContribution();
        if (capabilities != null) {
            for (AgentCapability capability : capabilities) {
                contribution.add(capability);
            }
        }
        return contribution;
    }

    public AgentCapabilityContribution add(AgentCapability capability) {
        if (capability == null) {
            return this;
        }
        List<Object> capabilityTools = capability.getTools();
        if (capabilityTools != null) {
            tools.addAll(capabilityTools);
        }
        List<PermissionRule> rules = capability.getPermissionRules();
        if (rules != null) {
            permissionRules.addAll(rules);
        }
        String prompt = capability.getSystemPrompt();
        if (prompt != null && !prompt.trim().isEmpty()) {
            systemPrompt.append(prompt);
        }
        return this;
    }

    public List<Object> getTools() {
        return tools;
    }

    public List<PermissionRule> getPermissionRules() {
        return permissionRules;
    }

    public String getSystemPrompt() {
        return systemPrompt.toString();
    }

    public boolean isEmpty() {
        return tools.isEmpty() && permissionRules.isEmpty() && systemPrompt.length() == 0;
    }
}
