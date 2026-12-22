package cloud.changlu.agentforge.service.schedule.tool.domain.capability;

import cloud.changlu.agentforge.service.schedule.tool.domain.permission.PermissionRule;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 工具能力标准契约（SPI，JDK8）。
 *
 * <p>能力模块向外提供一份「能力集合」：可用工具、系统提示词片段、工具权限规则、只读工具名。
 * 宿主通过 {@link AgentCapabilityContribution} 统一收集这三类产物并完成装配，
 * 因此新增能力模块只需实现本接口（或返回 {@link CapabilityToolAssembly}），无需改动宿主装配流程。
 *
 * <p>{@link CapabilityToolAssembly} 是该契约的开箱即用实现。
 */
public interface AgentCapability {

    /** 能力标识，便于日志/去重；默认取实现类简单名。 */
    default String getName() {
        return getClass().getSimpleName();
    }

    /** 可注册的 @Tool 注解对象列表。 */
    List<Object> getTools();

    /** 追加到 system prompt 的说明片段，可为空。 */
    default String getSystemPrompt() {
        return "";
    }

    /** 工具权限规则，可为空。 */
    default List<PermissionRule> getPermissionRules() {
        return Collections.emptyList();
    }

    /** 只读工具名，可为空。 */
    default Set<String> getReadOnlyToolNames() {
        return Collections.emptySet();
    }

    /** 是否为空能力（无工具、无规则、无提示词）。 */
    default boolean isEmpty() {
        List<Object> toolList = getTools();
        String prompt = getSystemPrompt();
        return (toolList == null || toolList.isEmpty())
                && getPermissionRules().isEmpty()
                && (prompt == null || prompt.trim().isEmpty());
    }
}
