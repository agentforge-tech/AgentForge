package cloud.changlu.agentforge.service.modules.plugins.local.component.agent;

import cloud.changlu.agentforge.agent.component.tool.local.LocalToolFactory;
import cloud.changlu.agentforge.model.tool.ToolExecutor;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;
import cloud.changlu.agentforge.service.modules.agent.domain.config.LocalToolConfig;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginInstallMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginInstallPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.transfer.LocalPluginTransfer;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginToolVo;
import cloud.changlu.agentforge.service.modules.plugins.local.support.LocalPluginInstanceFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 本地插件工具的 Agent 装配入口：按 Agent 绑定的本地插件实例装配 {@code @Tool} 工具表。
 *
 * <p>与 {@code HttpAgentToolLoader} / {@code McpAgentToolLoader} 同构：单个插件失败只 WARN 跳过，不阻断 Agent 构建；
 * 全局工具名去重（{@code ToolService} 同名重复注册会抛异常）。
 *
 * <p>Agent 绑定层过滤：按 {@code LocalToolConfig.toolNames} 收窄到 Agent 勾选的子集（为空表示使用该实例 工具组全集）；工具组是否可见由定义表
 * {@code tools[].defaultEnabled} 提供，不再有实例级开关。
 *
 * @author changlu
 * @since 2026-12-25
 */
@Component
public class LocalAgentToolLoader {

    private static final Logger LOGGER = LoggerFactory.getLogger(LocalAgentToolLoader.class);

    private static final int STATUS_ENABLED = 1;

    private final LocalPluginInstallMapper installMapper;
    private final LocalPluginMapper pluginMapper;
    private final LocalPluginTransfer transfer;
    private final LocalPluginInstanceFactory instanceFactory;

    public LocalAgentToolLoader(
            LocalPluginInstallMapper installMapper,
            LocalPluginMapper pluginMapper,
            LocalPluginTransfer transfer,
            LocalPluginInstanceFactory instanceFactory) {
        this.installMapper = installMapper;
        this.pluginMapper = pluginMapper;
        this.transfer = transfer;
        this.instanceFactory = instanceFactory;
    }

    public Map<ToolSpecification, ToolExecutor> load(List<LocalToolConfig> configs) {
        return loadWithThought(configs, false);
    }

    /**
     * 加载本地插件工具，可选择向工具 Schema 注入思考参数。
     *
     * @param configs Agent 配置中绑定的本地插件实例与勾选工具
     * @param withThought 是否追加必填的思考参数
     * @return 工具表，可直接注册到 {@code ToolService}
     */
    public Map<ToolSpecification, ToolExecutor> loadWithThought(
            List<LocalToolConfig> configs, boolean withThought) {
        if (configs == null || configs.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<ToolSpecification, ToolExecutor> result =
                new LinkedHashMap<ToolSpecification, ToolExecutor>();
        Set<String> names = new HashSet<String>();
        Set<Long> visitedInstances = new HashSet<Long>();
        for (LocalToolConfig config : configs) {
            if (config == null || config.getPluginId() == null) {
                continue;
            }
            if (!visitedInstances.add(config.getPluginId())) {
                LOGGER.warn(
                        "[LOCAL-Agent] duplicate plugin instance skipped: {}",
                        config.getPluginId());
                continue;
            }
            try {
                Map<ToolSpecification, ToolExecutor> tools = loadOne(config, withThought);
                for (Map.Entry<ToolSpecification, ToolExecutor> entry : tools.entrySet()) {
                    if (!names.add(entry.getKey().name())) {
                        LOGGER.warn(
                                "[LOCAL-Agent] duplicate tool skipped: {}", entry.getKey().name());
                        continue;
                    }
                    result.put(entry.getKey(), entry.getValue());
                }
            } catch (RuntimeException e) {
                LOGGER.warn(
                        "[LOCAL-Agent] plugin load failed, pluginId={}, error={}",
                        config.getPluginId(),
                        e.getMessage(),
                        e);
            }
        }
        return result;
    }

    private Map<ToolSpecification, ToolExecutor> loadOne(
            LocalToolConfig config, boolean withThought) {
        LocalPluginInstallPojo install = installMapper.selectById(config.getPluginId());
        if (install == null
                || install.getStatus() == null
                || install.getStatus() != STATUS_ENABLED) {
            return Collections.emptyMap();
        }
        LocalPluginPojo plugin = pluginMapper.selectById(install.getPluginId());
        if (plugin == null || plugin.getStatus() == null || plugin.getStatus() != STATUS_ENABLED) {
            return Collections.emptyMap();
        }
        Map<String, Object> pluginConfig = transfer.parseMap(install.getPluginConfig());
        Object toolsInstance =
                instanceFactory.getOrCreate(install.getId(), plugin.getImpl(), pluginConfig);

        Map<ToolSpecification, ToolExecutor> allTools =
                LocalToolFactory.buildLocalToolsWithThought(
                        Collections.<Object>singletonList(toolsInstance), withThought);
        if (allTools.isEmpty()) {
            LOGGER.warn(
                    "[LOCAL-Agent] no @Tool method found on {} for plugin {}",
                    plugin.getImpl(),
                    plugin.getCode());
            return Collections.emptyMap();
        }

        Set<String> selected = selectedToolNames(config);
        Map<ToolSpecification, ToolExecutor> filtered =
                new LinkedHashMap<ToolSpecification, ToolExecutor>();
        for (Map.Entry<ToolSpecification, ToolExecutor> entry : allTools.entrySet()) {
            String name = entry.getKey().name();
            if (selected != null && !selected.contains(name)) {
                continue;
            }
            filtered.put(entry.getKey(), entry.getValue());
        }
        if (LOGGER.isWarnEnabled()) {
            for (LocalPluginToolVo declared : transfer.parseTools(plugin.getTools())) {
                if (!containsTool(allTools, declared.getName())) {
                    LOGGER.warn(
                            "[LOCAL-Agent] tool {} declared in plugin {} tools JSON but missing on {}",
                            declared.getName(),
                            plugin.getCode(),
                            plugin.getImpl());
                }
            }
        }
        return filtered;
    }

    /** Agent 勾选的工具名集合；为空（null 或空数组）表示不过滤（使用实例当前可用工具全集）。 */
    private Set<String> selectedToolNames(LocalToolConfig config) {
        String[] toolNames = config.getToolNames();
        if (toolNames == null || toolNames.length == 0) {
            return null;
        }
        List<String> names = new ArrayList<String>();
        for (String name : toolNames) {
            if (name != null && !name.trim().isEmpty()) {
                names.add(name.trim());
            }
        }
        return names.isEmpty() ? null : new HashSet<String>(names);
    }

    private boolean containsTool(Map<ToolSpecification, ToolExecutor> tools, String name) {
        for (ToolSpecification specification : tools.keySet()) {
            if (name.equals(specification.name())) {
                return true;
            }
        }
        return false;
    }
}
