package cloud.changlu.agentforge.service.modules.agent.domain.config;

import java.util.Arrays;

/**
 * Agent 中绑定的本地插件实例及勾选的工具。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalToolConfig {

    /** 本地插件实例ID（ai_plugin_local_install.id） */
    private Long pluginId;

    /** Agent 勾选的工具名集合；为空表示使用该实例当前可用工具全集 */
    private String[] toolNames;

    public Long getPluginId() {
        return pluginId;
    }

    public void setPluginId(Long pluginId) {
        this.pluginId = pluginId;
    }

    public String[] getToolNames() {
        return toolNames;
    }

    public void setToolNames(String[] toolNames) {
        this.toolNames = toolNames;
    }

    @Override
    public String toString() {
        return "LocalToolConfig{pluginId="
                + pluginId
                + ", toolNames="
                + Arrays.toString(toolNames)
                + '}';
    }
}
