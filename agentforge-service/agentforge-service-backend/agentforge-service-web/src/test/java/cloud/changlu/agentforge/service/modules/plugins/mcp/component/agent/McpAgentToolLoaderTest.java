package cloud.changlu.agentforge.service.modules.plugins.mcp.component.agent;

import cloud.changlu.agentforge.model.tool.ToolExecutor;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;
import cloud.changlu.agentforge.service.modules.agent.domain.config.McpToolConfig;
import cloud.changlu.agentforge.service.modules.plugins.mcp.dao.McpPluginMapper;
import cloud.changlu.agentforge.service.modules.plugins.mcp.dao.McpPluginServerMapper;
import cloud.changlu.agentforge.service.modules.plugins.mcp.domain.pojo.McpPluginPojo;
import cloud.changlu.agentforge.service.modules.plugins.mcp.domain.pojo.McpPluginServerPojo;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * MCP Agent 装配验证：serverIds 为空 = 加载该插件全部启用 Server（与本地插件空工具名 = 全集对齐）。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class McpAgentToolLoaderTest {

    @Test
    public void loadsAllEnabledServersWhenServerIdsEmpty() {
        McpPluginPojo plugin = plugin(7L);
        McpPluginServerPojo enabled = server(101L, 7L, "搜索服务", 1);
        McpPluginServerPojo disabled = server(102L, 7L, "停用服务", 0);
        AtomicInteger byPluginCalls = new AtomicInteger();
        AtomicInteger byIdsCalls = new AtomicInteger();

        McpAgentToolLoader loader = loader(plugin, enabled, disabled, byPluginCalls, byIdsCalls);

        loader.loadWithThought(Collections.singletonList(config(7L)), false);

        assertEquals("serverIds 为空时应查询插件下全部 Server（不再直接跳过）", 1, byPluginCalls.get());
        assertEquals("未使用显式 serverIds 清单时不走 selectByIds", 0, byIdsCalls.get());
    }

    @Test
    public void usesExplicitServerIdsWhenProvided() {
        McpPluginPojo plugin = plugin(7L);
        AtomicInteger byPluginCalls = new AtomicInteger();
        AtomicInteger byIdsCalls = new AtomicInteger();

        McpAgentToolLoader loader = loader(plugin, null, null, byPluginCalls, byIdsCalls);

        McpToolConfig config = config(7L);
        config.setServerIds(new Long[] {101L});
        loader.loadWithThought(Collections.singletonList(config), false);

        assertEquals("显式 serverIds 走 selectByIds", 1, byIdsCalls.get());
        assertEquals("显式 serverIds 不查全量", 0, byPluginCalls.get());
    }

    @Test
    public void skipsUnavailablePlugin() {
        McpPluginPojo disabledPlugin = plugin(8L);
        disabledPlugin.setStatus(0);
        AtomicInteger byPluginCalls = new AtomicInteger();
        AtomicInteger byIdsCalls = new AtomicInteger();

        McpAgentToolLoader loader = loader(disabledPlugin, null, null, byPluginCalls, byIdsCalls);

        Map<ToolSpecification, ToolExecutor> tools =
                loader.loadWithThought(Collections.singletonList(config(8L)), false);

        assertTrue(tools.isEmpty());
        assertEquals("插件不可用时不查询 Server", 0, byPluginCalls.get());
    }

    @Test
    public void ignoresNullAndEmptyConfigs() {
        AtomicInteger calls = new AtomicInteger();
        McpAgentToolLoader loader = loader(plugin(9L), null, null, calls, new AtomicInteger());

        assertTrue(loader.loadWithThought(null, false).isEmpty());
        assertTrue(loader.loadWithThought(Collections.<McpToolConfig>emptyList(), false).isEmpty());
        McpAgentToolLoader loader2 = loader(null, null, null, calls, new AtomicInteger());
        assertTrue(
                loader2.loadWithThought(Collections.singletonList(new McpToolConfig()), false)
                        .isEmpty());
        assertEquals("空配置不触发任何 Server 查询", 0, calls.get());
    }

    // ---------------------------------------------------------------- 脚手架

    private static McpToolConfig config(Long pluginId) {
        McpToolConfig config = new McpToolConfig();
        config.setPluginId(pluginId);
        return config;
    }

    private static McpPluginPojo plugin(Long id) {
        McpPluginPojo pojo = new McpPluginPojo();
        pojo.setId(id);
        pojo.setName("测试 MCP 插件");
        pojo.setStatus(1);
        pojo.setIsDeleted(0);
        return pojo;
    }

    private static McpPluginServerPojo server(Long id, Long pluginId, String name, Integer status) {
        McpPluginServerPojo pojo = new McpPluginServerPojo();
        pojo.setId(id);
        pojo.setPluginId(pluginId);
        pojo.setServerName(name);
        pojo.setStatus(status);
        pojo.setIsDeleted(0);
        return pojo;
    }

    private static McpAgentToolLoader loader(
            final McpPluginPojo plugin,
            final McpPluginServerPojo first,
            final McpPluginServerPojo second,
            final AtomicInteger byPluginCalls,
            final AtomicInteger byIdsCalls) {
        McpPluginMapper pluginMapper =
                (McpPluginMapper)
                        Proxy.newProxyInstance(
                                McpPluginMapper.class.getClassLoader(),
                                new Class<?>[] {McpPluginMapper.class},
                                (target, method, args) -> {
                                    if ("selectById".equals(method.getName())) {
                                        Long id = (Long) args[0];
                                        return plugin != null && id.equals(plugin.getId())
                                                ? plugin
                                                : null;
                                    }
                                    return null;
                                });
        McpPluginServerMapper serverMapper =
                (McpPluginServerMapper)
                        Proxy.newProxyInstance(
                                McpPluginServerMapper.class.getClassLoader(),
                                new Class<?>[] {McpPluginServerMapper.class},
                                (target, method, args) -> {
                                    if ("selectByPluginId".equals(method.getName())) {
                                        byPluginCalls.incrementAndGet();
                                        return first == null
                                                ? Collections.<McpPluginServerPojo>emptyList()
                                                : new ArrayList<McpPluginServerPojo>(
                                                        Arrays.asList(first, second));
                                    }
                                    if ("selectByIds".equals(method.getName())) {
                                        byIdsCalls.incrementAndGet();
                                        return Collections.<McpPluginServerPojo>emptyList();
                                    }
                                    return null;
                                });
        return new McpAgentToolLoader(pluginMapper, serverMapper, new ObjectMapper());
    }
}
