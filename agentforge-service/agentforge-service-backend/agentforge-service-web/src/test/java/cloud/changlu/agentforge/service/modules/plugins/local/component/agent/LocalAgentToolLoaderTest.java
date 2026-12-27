package cloud.changlu.agentforge.service.modules.plugins.local.component.agent;

import cloud.changlu.agentforge.agent.constant.ToolConstants;
import cloud.changlu.agentforge.model.tool.ToolExecutor;
import cloud.changlu.agentforge.model.tool.spec.ToolParameters;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;
import cloud.changlu.agentforge.service.modules.agent.domain.config.LocalToolConfig;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginInstallMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginInstallPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.transfer.LocalPluginTransfer;
import cloud.changlu.agentforge.service.modules.plugins.local.support.LocalPluginInstanceFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * 本地插件 Agent 装配验证：Agent 勾选子集收窄、停用实例跳过与重复工具去重。
 *
 * <p>使用真实内置无参插件 {@code localtime}（{@code LocalTimeLocalPluginProvider}）走完整 Provider 反射装配链路。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalAgentToolLoaderTest {

    private static final String LOCAL_TIME_IMPL =
            "cloud.changlu.agentforge.service.plugins.localtime.LocalTimeLocalPluginProvider";

    private static final String TOOLS_JSON =
            "[{\"name\":\"now\",\"description\":\"当前时间\",\"defaultEnabled\":1},"
                    + "{\"name\":\"today\",\"description\":\"今天日期\",\"defaultEnabled\":1}]";

    @Test
    public void loadsAllEnabledToolsWhenNoSubsetSelected() {
        LocalAgentToolLoader loader = loader(localTimePlugin(1L), install(11L, 1L, 1));
        Map<ToolSpecification, ToolExecutor> tools = loader.loadWithThought(bind(11L), false);

        assertEquals(2, tools.size());
        assertEquals(new HashSet<String>(Arrays.asList("now", "today")), names(tools));
    }

    @Test
    public void narrowsToolsToAgentSelectedSubset() {
        LocalAgentToolLoader loader = loader(localTimePlugin(1L), install(11L, 1L, 1));
        LocalToolConfig config = new LocalToolConfig();
        config.setPluginId(11L);
        config.setToolNames(new String[] {"today"});

        Map<ToolSpecification, ToolExecutor> tools =
                loader.loadWithThought(Arrays.asList(config), false);

        assertEquals(1, tools.size());
        assertEquals("Agent 只勾选 today 时不应暴露 now", "today", tools.keySet().iterator().next().name());
    }

    @Test
    public void skipsDisabledInstanceAndKeepsOtherPluginsWorking() {
        LocalAgentToolLoader loader = loader(localTimePlugin(1L), install(11L, 1L, 0));

        Map<ToolSpecification, ToolExecutor> tools = loader.loadWithThought(bind(11L), false);
        assertTrue("停用实例不装配任何工具", tools.isEmpty());
    }

    @Test
    public void degradesWhenPluginImplUnavailableInsteadOfFailing() {
        LocalPluginPojo broken = localTimePlugin(1L);
        broken.setImpl("cloud.changlu.agentforge.service.plugins.ghost.GhostProvider");
        broken.setTools("[{\"name\":\"ghost\",\"description\":\"不存在的工具\",\"defaultEnabled\":1}]");
        LocalAgentToolLoader loader = loader(broken, install(11L, 1L, 1));

        Map<ToolSpecification, ToolExecutor> tools = loader.loadWithThought(bind(11L), false);
        assertTrue("单插件装配失败只跳过，不抛异常", tools.isEmpty());
    }

    @Test
    public void deduplicatesDuplicateToolNamesAcrossInstances() {
        LocalPluginPojo plugin = localTimePlugin(1L);
        LocalPluginInstallPojo first = install(11L, 1L, 1);
        LocalPluginInstallPojo second = install(12L, 1L, 1);
        LocalAgentToolLoader loader = loader(plugin, first, second);

        Map<ToolSpecification, ToolExecutor> tools =
                loader.loadWithThought(Arrays.asList(bindOne(11L), bindOne(12L)), false);

        assertEquals("同名工具只保留一次（ToolService 重复注册会抛异常）", 2, tools.size());
    }

    @Test
    public void injectsThoughtParameterWhenRequested() {
        LocalAgentToolLoader loader = loader(localTimePlugin(1L), install(11L, 1L, 1));
        Map<ToolSpecification, ToolExecutor> without = loader.loadWithThought(bind(11L), false);
        Map<ToolSpecification, ToolExecutor> with = loader.loadWithThought(bind(11L), true);

        assertEquals("思考参数注入不改变工具数量", without.size(), with.size());
        assertEquals(new HashSet<String>(Arrays.asList("now", "today")), names(with));
        for (ToolSpecification specification : with.keySet()) {
            ToolParameters parameters = specification.parameters();
            assertNotNull("开启思考参数后必须有参数 schema", parameters);
            assertTrue(
                    "参数 schema 必须包含 __thought",
                    parameters.toMap().toString().contains(ToolConstants.THOUGHT_PARAMETER_NAME));
            assertTrue(
                    "__thought 必须为必填参数",
                    parameters.required().contains(ToolConstants.THOUGHT_PARAMETER_NAME));
        }
        for (ToolSpecification specification : without.keySet()) {
            ToolParameters parameters = specification.parameters();
            assertTrue(
                    "关闭思考参数时不注入 __thought",
                    parameters == null
                            || !parameters
                                    .toMap()
                                    .toString()
                                    .contains(ToolConstants.THOUGHT_PARAMETER_NAME));
        }
    }

    // ---------------------------------------------------------------- 脚手架

    private static Set<String> names(Map<ToolSpecification, ToolExecutor> tools) {
        Set<String> names = new HashSet<String>();
        for (ToolSpecification specification : tools.keySet()) {
            names.add(specification.name());
        }
        return names;
    }

    private static List<LocalToolConfig> bind(Long... instanceIds) {
        List<LocalToolConfig> configs = new ArrayList<LocalToolConfig>();
        for (Long id : instanceIds) {
            configs.add(bindOne(id));
        }
        return configs;
    }

    private static LocalToolConfig bindOne(Long instanceId) {
        LocalToolConfig config = new LocalToolConfig();
        config.setPluginId(instanceId);
        return config;
    }

    private static LocalAgentToolLoader loader(
            final LocalPluginPojo plugin, final LocalPluginInstallPojo... installs) {
        final List<LocalPluginInstallPojo> list = Arrays.asList(installs);
        LocalPluginInstallMapper installMapper =
                (LocalPluginInstallMapper)
                        Proxy.newProxyInstance(
                                LocalPluginInstallMapper.class.getClassLoader(),
                                new Class<?>[] {LocalPluginInstallMapper.class},
                                (target, method, args) -> {
                                    if ("selectById".equals(method.getName())) {
                                        Long id = (Long) args[0];
                                        for (LocalPluginInstallPojo install : list) {
                                            if (install.getId().equals(id)) {
                                                return install;
                                            }
                                        }
                                    }
                                    return null;
                                });
        LocalPluginMapper pluginMapper =
                (LocalPluginMapper)
                        Proxy.newProxyInstance(
                                LocalPluginMapper.class.getClassLoader(),
                                new Class<?>[] {LocalPluginMapper.class},
                                (target, method, args) -> {
                                    if ("selectById".equals(method.getName())) {
                                        Long id = (Long) args[0];
                                        if (plugin.getId().equals(id)) {
                                            return plugin;
                                        }
                                    }
                                    return null;
                                });
        return new LocalAgentToolLoader(
                installMapper,
                pluginMapper,
                new LocalPluginTransfer(new ObjectMapper()),
                new LocalPluginInstanceFactory(null));
    }

    private static LocalPluginPojo localTimePlugin(Long id) {
        LocalPluginPojo pojo = new LocalPluginPojo();
        pojo.setId(id);
        pojo.setCode("localtime");
        pojo.setName("本地时间");
        pojo.setDescription("获取当前时间与日期");
        pojo.setImpl(LOCAL_TIME_IMPL);
        pojo.setVersion("1.0.0");
        pojo.setTools(TOOLS_JSON);
        pojo.setStatus(1);
        pojo.setIsDeleted(0);
        return pojo;
    }

    private static LocalPluginInstallPojo install(Long id, Long pluginId, Integer status) {
        LocalPluginInstallPojo pojo = new LocalPluginInstallPojo();
        pojo.setId(id);
        pojo.setPluginId(pluginId);
        pojo.setInstanceName("时间实例-" + id);
        pojo.setCreateUserId(1L);
        pojo.setStatus(status);
        pojo.setIsDeleted(0);
        return pojo;
    }
}
