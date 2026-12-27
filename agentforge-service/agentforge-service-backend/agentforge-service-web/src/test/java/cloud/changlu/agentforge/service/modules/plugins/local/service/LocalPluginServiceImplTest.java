package cloud.changlu.agentforge.service.modules.plugins.local.service;

import cloud.changlu.agentforge.service.common.pager.PageResult;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginAgentRefMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginCategoryMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginInstallMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.dao.LocalPluginMapper;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginCategoryPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginInstallPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo.LocalPluginPojo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginConfigReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginInstallReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.req.LocalPluginQueryReq;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.transfer.LocalPluginTransfer;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginConfigFieldVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginDetailVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginInstanceVo;
import cloud.changlu.agentforge.service.modules.plugins.local.domain.vo.LocalPluginVo;
import cloud.changlu.agentforge.service.modules.plugins.local.service.impl.LocalPluginServiceImpl;
import cloud.changlu.agentforge.service.modules.plugins.local.support.LocalPluginInstanceFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * 本地插件核心接口验证：插件市场分页、实例分页与搜索、安装参数初始化、配置校验与 Agent 绑定计数。
 *
 * <p>本测试不依赖 Spring 容器与数据库，Mapper 通过动态代理桩实现。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalPluginServiceImplTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String TOOLS_JSON =
            "[{\"name\":\"webSearch\",\"description\":\"公开网页搜索\",\"defaultEnabled\":1,\"sortOrder\":1},"
                    + "{\"name\":\"webCurl\",\"description\":\"安全只读 curl\",\"defaultEnabled\":0,\"sortOrder\":2}]";

    private static final String SCHEMA_JSON =
            "[{\"name\":\"baseUrl\",\"label\":\"服务地址\",\"dataTypeValue\":1,\"required\":1,\"sortOrder\":1},"
                    + "{\"name\":\"timeout\",\"label\":\"超时秒数\",\"dataTypeValue\":2,\"required\":0,\"sortOrder\":2}]";

    private static final String DEFAULT_CONFIG_JSON =
            "{\"baseUrl\":\"http://openreach.local:8089\",\"timeout\":30}";

    // ---------------------------------------------------------------- 插件市场

    @Test
    public void pageMarketMergesCategoryAndCreatedCount() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginPojo localTime = plugin(2L, "localtime", "本地时间", 2L);
        LocalPluginCategoryPojo category = category(1L, "联网搜索");
        LocalPluginInstallPojo install = install(11L, 1L, "OpenReach 实例", 1, null);

        LocalPluginServiceImpl service =
                service(
                        Arrays.asList(openReach, localTime),
                        Collections.singletonList(install),
                        Collections.singletonList(category),
                        Collections.<String>emptyList());

        LocalPluginQueryReq req = new LocalPluginQueryReq();
        req.setPageNum(1);
        req.setPageSize(6);
        PageResult<List<LocalPluginVo>> result = service.pageMarket(req);

        assertEquals(2L, result.getTotalCount());
        assertEquals(1, result.getTotalPage());
        LocalPluginVo first = result.getData().get(0);
        assertEquals("openreach", first.getCode());
        assertEquals("联网搜索", first.getCategoryName());
        assertEquals("已创建实例数按用户维度聚合", 1, first.getCreatedCount());
        assertTrue("配置 schema 非空即视为有参插件", first.isHasParam());
        assertEquals("工具组随定义返回", 2, first.getTools().size());
        assertEquals(2L, result.getData().get(1).getCategoryId().longValue());
        assertEquals("未安装的插件实例数为 0", 0, result.getData().get(1).getCreatedCount());
    }

    @Test
    public void pageMarketClampsPageSizeAndReturnsEmptyBeyondLastPage() {
        List<LocalPluginPojo> plugins = new ArrayList<LocalPluginPojo>();
        for (int i = 1; i <= 8; i++) {
            plugins.add(plugin((long) i, "p" + i, "插件" + i, null));
        }
        LocalPluginServiceImpl service =
                service(
                        plugins,
                        Collections.<LocalPluginInstallPojo>emptyList(),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        LocalPluginQueryReq req = new LocalPluginQueryReq();
        req.setPageNum(1);
        req.setPageSize(9999);
        PageResult<List<LocalPluginVo>> result = service.pageMarket(req);

        assertEquals("每页条数上限 50", 50, result.getPageSize());
        assertEquals(8L, result.getTotalCount());
        assertEquals(8, result.getData().size());

        req.setPageNum(5);
        req.setPageSize(6);
        PageResult<List<LocalPluginVo>> beyond = service.pageMarket(req);
        assertTrue("超出末页返回空列表", beyond.getData().isEmpty());
        assertEquals(8L, beyond.getTotalCount());
    }

    // ---------------------------------------------------------------- 我的本地插件（实例）

    @Test
    public void pageInstancesCountsEnabledToolsAndAgentBinds() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginInstallPojo install = install(11L, 1L, "我的联网工具", 1, DEFAULT_CONFIG_JSON);
        String agentConfig =
                "{\"pluginConfig\":{\"localPlugins\":[{\"pluginId\":11,\"toolNames\":[\"webSearch\"]}]}}";

        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Collections.singletonList(install),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.singletonList(agentConfig));

        PageResult<List<LocalPluginInstanceVo>> result =
                service.pageInstances(new LocalPluginQueryReq());

        assertEquals(1L, result.getTotalCount());
        LocalPluginInstanceVo vo = result.getData().get(0);
        assertEquals("我的联网工具", vo.getInstanceName());
        assertEquals("OpenReach 联网工具", vo.getPluginName());
        assertEquals(2, vo.getToolCount());
        assertEquals("webCurl 默认关闭，工具组仍返回 2 项（展示态随 defaultEnabled）", 2, vo.getToolCount());
        assertEquals("Agent 绑定计数来自 pluginConfig.localPlugins", 1, vo.getAgentBindCount());
    }

    @Test
    public void pageInstancesMatchesInstanceNameAndPluginDescription() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginPojo localTime = plugin(2L, "localtime", "本地时间", 2L);
        LocalPluginInstallPojo first = install(11L, 1L, "搜索实例", 1, null);
        LocalPluginInstallPojo second = install(12L, 2L, "时间实例", 1, null);

        LocalPluginServiceImpl service =
                service(
                        Arrays.asList(openReach, localTime),
                        Arrays.asList(first, second),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        LocalPluginQueryReq byInstanceName = new LocalPluginQueryReq();
        byInstanceName.setKeyword("搜索");
        assertEquals(1L, service.pageInstances(byInstanceName).getTotalCount());

        LocalPluginQueryReq byPluginName = new LocalPluginQueryReq();
        byPluginName.setKeyword("openreach");
        assertEquals("关键字匹配插件名称且不区分大小写", 1L, service.pageInstances(byPluginName).getTotalCount());

        LocalPluginQueryReq byDescription = new LocalPluginQueryReq();
        byDescription.setKeyword("联网");
        assertEquals("关键字匹配插件描述", 1L, service.pageInstances(byDescription).getTotalCount());

        LocalPluginQueryReq noMatch = new LocalPluginQueryReq();
        noMatch.setKeyword("不存在的关键字");
        assertEquals(0L, service.pageInstances(noMatch).getTotalCount());
    }

    @Test
    public void listBindableInstancesSkipsDisabledInstances() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginInstallPojo enabled = install(11L, 1L, "启用实例", 1, null);
        LocalPluginInstallPojo disabled = install(12L, 1L, "停用实例", 0, null);

        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Arrays.asList(enabled, disabled),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        List<LocalPluginDetailVo> rows = service.listBindableInstances();
        assertEquals(1, rows.size());
        assertEquals("启用实例", rows.get(0).getInstanceName());
        assertEquals("停用实例下全部工具不可用", 1, rows.get(0).getTools().get(0).getEnabled().intValue());
    }

    // ---------------------------------------------------------------- 安装

    @Test
    public void installFillsDefaultConfigWhenNoConfigSubmitted() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        final List<LocalPluginInstallPojo> inserted = new ArrayList<LocalPluginInstallPojo>();
        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Collections.<LocalPluginInstallPojo>emptyList(),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList(),
                        inserted);

        LocalPluginInstallReq req = new LocalPluginInstallReq();
        req.setInstanceName("联网工具 A");
        LocalPluginDetailVo detail = service.install(1L, req);

        assertEquals(1, inserted.size());
        LocalPluginInstallPojo pojo = inserted.get(0);
        assertEquals("联网工具 A", pojo.getInstanceName());
        assertEquals(Integer.valueOf(1), pojo.getStatus());
        assertEquals("http://openreach.local:8089", detail.getPluginConfig().get("baseUrl"));
        assertEquals(30, ((Number) detail.getPluginConfig().get("timeout")).intValue());
        assertEquals("webCurl 默认关闭", 0, detail.getTools().get(1).getEnabled().intValue());
        assertTrue(detail.isInstalled());
    }

    @Test
    public void installGeneratesDefaultInstanceNameWhenBlank() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        final List<LocalPluginInstallPojo> inserted = new ArrayList<LocalPluginInstallPojo>();
        LocalPluginInstallPojo existing = install(11L, 1L, "OpenReach 联网工具-1", 1, null);
        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Collections.singletonList(existing),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList(),
                        inserted);

        LocalPluginDetailVo detail = service.install(1L, null);
        assertEquals("默认实例名需跳过已占用序号", "OpenReach 联网工具-2", detail.getInstanceName());
    }

    @Test
    public void installRejectsDuplicateInstanceNameAndDisabledDefinition() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginPojo offShelf = plugin(2L, "localtime", "本地时间", 2L);
        offShelf.setStatus(0);
        LocalPluginInstallPojo existing = install(11L, 1L, "同名实例", 1, null);
        LocalPluginServiceImpl service =
                service(
                        Arrays.asList(openReach, offShelf),
                        Collections.singletonList(existing),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        LocalPluginInstallReq req = new LocalPluginInstallReq();
        req.setInstanceName("同名实例");
        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.install(1L, req);
                    }
                },
                "已存在同名插件实例");

        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.install(2L, null);
                    }
                },
                "已下架");
    }

    @Test
    public void installRejectsMissingRequiredConfigAndInvalidType() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        openReach.setDefaultConfig(null);
        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Collections.<LocalPluginInstallPojo>emptyList(),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        LocalPluginInstallReq missing = new LocalPluginInstallReq();
        Map<String, Object> submitted = new LinkedHashMap<String, Object>();
        submitted.put("timeout", "30");
        missing.setPluginConfig(submitted);
        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.install(1L, missing);
                    }
                },
                "为必填项");

        LocalPluginInstallReq badType = new LocalPluginInstallReq();
        Map<String, Object> badConfig = new LinkedHashMap<String, Object>();
        badConfig.put("baseUrl", "http://openreach.local:8089");
        badConfig.put("timeout", "abc");
        badType.setPluginConfig(badConfig);
        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.install(1L, badType);
                    }
                },
                "必须为整数");
    }

    @Test
    public void installForNoParamPluginKeepsConfigEmpty() {
        LocalPluginPojo localTime = plugin(2L, "localtime", "本地时间", 2L);
        localTime.setTools("[{\"name\":\"now\",\"description\":\"当前时间\",\"defaultEnabled\":1}]");
        localTime.setConfigSchema(null);
        localTime.setDefaultConfig(null);
        final List<LocalPluginInstallPojo> inserted = new ArrayList<LocalPluginInstallPojo>();
        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(localTime),
                        Collections.<LocalPluginInstallPojo>emptyList(),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList(),
                        inserted);

        LocalPluginDetailVo detail = service.install(2L, null);
        assertFalse("无参插件不做配置初始化", detail.isHasParam());
        assertTrue(detail.getPluginConfig().isEmpty());
        assertNull(inserted.get(0).getPluginConfig());
    }

    // ---------------------------------------------------------------- 配置保存

    @Test
    public void saveConfigMergesDefaultsAndValidatesSchema() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginInstallPojo install = install(11L, 1L, "实例", 1, DEFAULT_CONFIG_JSON);
        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Collections.singletonList(install),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        LocalPluginConfigReq req = new LocalPluginConfigReq();
        req.setInstanceName("重命名实例");
        Map<String, Object> submitted = new LinkedHashMap<String, Object>();
        submitted.put("baseUrl", "http://openreach.example.com");
        req.setPluginConfig(submitted);
        LocalPluginDetailVo detail = service.saveConfig(11L, req);

        assertEquals("重命名实例", detail.getInstanceName());
        assertEquals("http://openreach.example.com", detail.getPluginConfig().get("baseUrl"));
        assertEquals(
                "未提交的 timeout 回落 default_config",
                30,
                ((Number) detail.getPluginConfig().get("timeout")).intValue());

        LocalPluginConfigReq badReq = new LocalPluginConfigReq();
        Map<String, Object> badConfig = new LinkedHashMap<String, Object>();
        badConfig.put("baseUrl", "http://openreach.example.com");
        badConfig.put("timeout", "abc");
        badReq.setPluginConfig(badConfig);
        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.saveConfig(11L, badReq);
                    }
                },
                "必须为整数");
    }

    @Test
    public void saveConfigRejectsConfigForNoParamPlugin() {
        LocalPluginPojo localTime = plugin(2L, "localtime", "本地时间", 2L);
        localTime.setTools("[{\"name\":\"now\",\"description\":\"当前时间\",\"defaultEnabled\":1}]");
        localTime.setConfigSchema(null);
        localTime.setDefaultConfig(null);
        LocalPluginInstallPojo install = install(12L, 2L, "时间实例", 1, null);
        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(localTime),
                        Collections.singletonList(install),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        LocalPluginConfigReq req = new LocalPluginConfigReq();
        Map<String, Object> submitted = new LinkedHashMap<String, Object>();
        submitted.put("zone", "UTC");
        req.setPluginConfig(submitted);
        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.saveConfig(12L, req);
                    }
                },
                "无需配置参数");
    }

    // ---------------------------------------------------------------- 启停 / 卸载 / 详情

    @Test
    public void updateStatusRejectsInvalidStatus() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginInstallPojo install = install(11L, 1L, "实例", 1, DEFAULT_CONFIG_JSON);
        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Collections.singletonList(install),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        LocalPluginDetailVo disabled = service.updateStatus(11L, 0);
        assertEquals(Integer.valueOf(0), disabled.getStatus());
        // 停用实例在 Agent 装配层整体跳过（LocalAgentToolLoader），工具组展示不再随实例状态变化

        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.updateStatus(11L, 5);
                    }
                },
                "状态只能为 0");
    }

    @Test
    public void uninstallRejectsInstanceBoundByAgent() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginInstallPojo install = install(11L, 1L, "我的联网工具", 1, DEFAULT_CONFIG_JSON);
        String agentConfig =
                "{\"pluginConfig\":{\"localPlugins\":[{\"pluginId\":11,\"toolNames\":[\"webSearch\"]}]}}";

        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Collections.singletonList(install),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.singletonList(agentConfig));

        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.uninstall(11L);
                    }
                },
                "已被 1 个 Agent 绑定");
    }

    @Test
    public void uninstallSucceedsWhenInstanceNotBound() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginInstallPojo install = install(11L, 1L, "我的联网工具", 1, DEFAULT_CONFIG_JSON);

        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Collections.singletonList(install),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        service.uninstall(11L);
        PageResult<List<LocalPluginInstanceVo>> result =
                service.pageInstances(new LocalPluginQueryReq());
        assertEquals("未绑定实例删除后列表为空", 0L, result.getTotalCount());
    }

    @Test
    public void detailAndUninstallRejectMissingInstance() {
        LocalPluginServiceImpl service =
                service(
                        Collections.<LocalPluginPojo>emptyList(),
                        Collections.<LocalPluginInstallPojo>emptyList(),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.detail(999L);
                    }
                },
                "本地插件实例不存在");

        expectIllegalArgument(
                new Runnable() {
                    @Override
                    public void run() {
                        service.uninstall(999L);
                    }
                },
                "本地插件实例不存在");
    }

    @Test
    public void listCategoriesMapsSeedRows() {
        LocalPluginCategoryPojo category = category(1L, "联网搜索");
        LocalPluginServiceImpl service =
                service(
                        Collections.<LocalPluginPojo>emptyList(),
                        Collections.<LocalPluginInstallPojo>emptyList(),
                        Collections.singletonList(category),
                        Collections.<String>emptyList());

        assertEquals(1, service.listCategories().size());
        assertEquals("联网搜索", service.listCategories().get(0).getName());
    }

    @Test
    public void pageMarketFiltersByCategoryAndKeyword() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginPojo localTime = plugin(2L, "localtime", "本地时间", 2L);
        final List<Long> capturedCategoryIds = new ArrayList<Long>();
        final List<String> capturedKeywords = new ArrayList<String>();
        LocalPluginMapper pluginMapper =
                (LocalPluginMapper)
                        proxy(
                                LocalPluginMapper.class,
                                new StubHandler() {
                                    @Override
                                    public Object handle(String method, Object[] args) {
                                        if ("selectList".equals(method)) {
                                            capturedCategoryIds.add((Long) args[0]);
                                            capturedKeywords.add((String) args[1]);
                                            Long categoryId = (Long) args[0];
                                            String keyword = (String) args[1];
                                            List<LocalPluginPojo> rows =
                                                    new ArrayList<LocalPluginPojo>(
                                                            Arrays.asList(openReach, localTime));
                                            List<LocalPluginPojo> filtered =
                                                    new ArrayList<LocalPluginPojo>();
                                            for (LocalPluginPojo row : rows) {
                                                if (categoryId != null
                                                        && !categoryId.equals(
                                                                row.getCategoryId())) {
                                                    continue;
                                                }
                                                if (keyword != null
                                                        && !(row.getName()
                                                                        .toLowerCase()
                                                                        .contains(
                                                                                keyword
                                                                                        .toLowerCase())
                                                                || row.getDescription()
                                                                        .toLowerCase()
                                                                        .contains(
                                                                                keyword
                                                                                        .toLowerCase()))) {
                                                    continue;
                                                }
                                                filtered.add(row);
                                            }
                                            return filtered;
                                        }
                                        return defaultValue(method);
                                    }
                                });
        LocalPluginServiceImpl service =
                new LocalPluginServiceImpl(
                        pluginMapper,
                        installMapper(
                                Collections.<LocalPluginInstallPojo>emptyList(),
                                new ArrayList<LocalPluginInstallPojo>(),
                                null),
                        categoryMapper(Collections.<LocalPluginCategoryPojo>emptyList()),
                        agentRefMapper(Collections.<String>emptyList()),
                        new LocalPluginTransfer(OBJECT_MAPPER),
                        new LocalPluginInstanceFactory(null),
                        OBJECT_MAPPER);

        LocalPluginQueryReq req = new LocalPluginQueryReq();
        req.setCategoryId(2L);
        req.setKeyword("  时间  ");
        PageResult<List<LocalPluginVo>> result = service.pageMarket(req);

        assertEquals(Long.valueOf(2L), capturedCategoryIds.get(0));
        assertEquals("关键字两端空白被裁剪", "时间", capturedKeywords.get(0));
        assertEquals(1L, result.getTotalCount());
        assertEquals("localtime", result.getData().get(0).getCode());

        LocalPluginQueryReq blankKeyword = new LocalPluginQueryReq();
        blankKeyword.setKeyword("   ");
        service.pageMarket(blankKeyword);
        assertNull("空白关键字按无关键字处理", capturedKeywords.get(1));
    }

    // ---------------------------------------------------------------- 测试脚手架

    private static LocalPluginServiceImpl service(
            List<LocalPluginPojo> plugins,
            List<LocalPluginInstallPojo> installs,
            List<LocalPluginCategoryPojo> categories,
            List<String> agentConfigs) {
        return service(
                plugins,
                installs,
                categories,
                agentConfigs,
                new ArrayList<LocalPluginInstallPojo>());
    }

    private static LocalPluginServiceImpl service(
            List<LocalPluginPojo> plugins,
            List<LocalPluginInstallPojo> installs,
            List<LocalPluginCategoryPojo> categories,
            List<String> agentConfigs,
            List<LocalPluginInstallPojo> inserted) {
        return new LocalPluginServiceImpl(
                pluginMapper(plugins),
                installMapper(installs, inserted, null),
                categoryMapper(categories),
                agentRefMapper(agentConfigs),
                new LocalPluginTransfer(OBJECT_MAPPER),
                new LocalPluginInstanceFactory(null),
                OBJECT_MAPPER);
    }

    private static LocalPluginMapper pluginMapper(final List<LocalPluginPojo> plugins) {
        return (LocalPluginMapper)
                proxy(
                        LocalPluginMapper.class,
                        new StubHandler() {
                            @Override
                            public Object handle(String method, Object[] args) {
                                if ("selectById".equals(method)) {
                                    Long id = (Long) args[0];
                                    for (LocalPluginPojo plugin : plugins) {
                                        if (plugin.getId().equals(id)) {
                                            return plugin;
                                        }
                                    }
                                    return null;
                                }
                                if ("selectByIds".equals(method)) {
                                    @SuppressWarnings("unchecked")
                                    List<Long> ids = (List<Long>) args[0];
                                    List<LocalPluginPojo> rows = new ArrayList<LocalPluginPojo>();
                                    for (LocalPluginPojo plugin : plugins) {
                                        if (ids.contains(plugin.getId())) {
                                            rows.add(plugin);
                                        }
                                    }
                                    return rows;
                                }
                                if ("selectList".equals(method)) {
                                    Long categoryId = (Long) args[0];
                                    String keyword = (String) args[1];
                                    List<LocalPluginPojo> rows = new ArrayList<LocalPluginPojo>();
                                    for (LocalPluginPojo plugin : plugins) {
                                        if (categoryId != null
                                                && !categoryId.equals(plugin.getCategoryId())) {
                                            continue;
                                        }
                                        if (keyword != null
                                                && !(plugin.getName()
                                                                .toLowerCase()
                                                                .contains(keyword.toLowerCase())
                                                        || plugin.getDescription()
                                                                .toLowerCase()
                                                                .contains(keyword.toLowerCase()))) {
                                            continue;
                                        }
                                        rows.add(plugin);
                                    }
                                    return rows;
                                }
                                return defaultValue(method);
                            }
                        });
    }

    private static LocalPluginInstallMapper installMapper(
            final List<LocalPluginInstallPojo> installs,
            final List<LocalPluginInstallPojo> inserted,
            final Object unused) {
        final Set<Long> deletedIds = new HashSet<Long>();
        return (LocalPluginInstallMapper)
                proxy(
                        LocalPluginInstallMapper.class,
                        new StubHandler() {
                            @Override
                            public Object handle(String method, Object[] args) {
                                if ("selectById".equals(method)) {
                                    Long id = (Long) args[0];
                                    for (LocalPluginInstallPojo install : installs) {
                                        if (install.getId().equals(id)) {
                                            return install;
                                        }
                                    }
                                    return null;
                                }
                                if ("selectByUser".equals(method)) {
                                    List<LocalPluginInstallPojo> rows =
                                            new ArrayList<LocalPluginInstallPojo>();
                                    for (LocalPluginInstallPojo install : installs) {
                                        if (!deletedIds.contains(install.getId())) {
                                            rows.add(install);
                                        }
                                    }
                                    return rows;
                                }
                                if ("selectByPluginIdAndUser".equals(method)) {
                                    Long pluginId = (Long) args[0];
                                    List<LocalPluginInstallPojo> rows =
                                            new ArrayList<LocalPluginInstallPojo>();
                                    for (LocalPluginInstallPojo install : installs) {
                                        if (pluginId.equals(install.getPluginId())) {
                                            rows.add(install);
                                        }
                                    }
                                    return rows;
                                }
                                if ("countByInstanceName".equals(method)) {
                                    Long pluginId = (Long) args[0];
                                    String instanceName = (String) args[2];
                                    Long excludeId = (Long) args[3];
                                    long count = 0;
                                    for (LocalPluginInstallPojo install : installs) {
                                        if (pluginId.equals(install.getPluginId())
                                                && instanceName.equals(install.getInstanceName())
                                                && (excludeId == null
                                                        || !excludeId.equals(install.getId()))) {
                                            count++;
                                        }
                                    }
                                    return count;
                                }
                                if ("insert".equals(method)) {
                                    LocalPluginInstallPojo pojo = (LocalPluginInstallPojo) args[0];
                                    pojo.setId(100L + inserted.size());
                                    inserted.add(pojo);
                                    return 1;
                                }
                                if ("deleteById".equals(method)) {
                                    Long id = (Long) args[0];
                                    deletedIds.add(id);
                                    return 1;
                                }
                                if ("update".equals(method) || "updateStatus".equals(method)) {
                                    return 1;
                                }
                                return defaultValue(method);
                            }
                        });
    }

    private static LocalPluginCategoryMapper categoryMapper(
            final List<LocalPluginCategoryPojo> categories) {
        return (LocalPluginCategoryMapper)
                proxy(
                        LocalPluginCategoryMapper.class,
                        new StubHandler() {
                            @Override
                            public Object handle(String method, Object[] args) {
                                if ("selectList".equals(method)) {
                                    return new ArrayList<LocalPluginCategoryPojo>(categories);
                                }
                                return defaultValue(method);
                            }
                        });
    }

    private static LocalPluginAgentRefMapper agentRefMapper(final List<String> agentConfigs) {
        return (LocalPluginAgentRefMapper)
                proxy(
                        LocalPluginAgentRefMapper.class,
                        new StubHandler() {
                            @Override
                            public Object handle(String method, Object[] args) {
                                if ("selectAgentConfigs".equals(method)) {
                                    return new ArrayList<String>(agentConfigs);
                                }
                                return defaultValue(method);
                            }
                        });
    }

    private interface StubHandler {
        Object handle(String method, Object[] args);
    }

    private static Object proxy(Class<?> type, final StubHandler handler) {
        return Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] {type},
                (target, method, args) -> handler.handle(method.getName(), args));
    }

    private static Object defaultValue(String method) {
        if (method.startsWith("get")) {
            return null;
        }
        return null;
    }

    private static LocalPluginPojo plugin(Long id, String code, String name, Long categoryId) {
        LocalPluginPojo pojo = new LocalPluginPojo();
        pojo.setId(id);
        pojo.setCode(code);
        pojo.setName(name);
        pojo.setDescription("openreach".equals(code) ? "联网搜索、网页读取等本地工具" : "本地时间工具");
        pojo.setIcon("🧩");
        pojo.setImpl("cloud.changlu.agentforge.service.plugins." + code + ".Provider");
        pojo.setVersion("1.0.0");
        pojo.setCategoryId(categoryId);
        pojo.setTools(TOOLS_JSON);
        pojo.setConfigSchema("openreach".equals(code) ? SCHEMA_JSON : null);
        pojo.setDefaultConfig("openreach".equals(code) ? DEFAULT_CONFIG_JSON : null);
        pojo.setStatus(1);
        pojo.setSortOrder(1);
        pojo.setCreateUserId(1L);
        pojo.setIsDeleted(0);
        return pojo;
    }

    private static LocalPluginCategoryPojo category(Long id, String name) {
        LocalPluginCategoryPojo pojo = new LocalPluginCategoryPojo();
        pojo.setId(id);
        pojo.setName(name);
        pojo.setDescription(name + "分类");
        pojo.setIcon("🔍");
        pojo.setSortOrder(1);
        pojo.setStatus(1);
        pojo.setIsDeleted(0);
        return pojo;
    }

    private static LocalPluginInstallPojo install(
            Long id, Long pluginId, String instanceName, Integer status, String pluginConfig) {
        LocalPluginInstallPojo pojo = new LocalPluginInstallPojo();
        pojo.setId(id);
        pojo.setPluginId(pluginId);
        pojo.setInstanceName(instanceName);
        pojo.setCreateUserId(1L);
        pojo.setPluginConfig(pluginConfig);
        pojo.setStatus(status);
        pojo.setIsDeleted(0);
        pojo.setCreateTime(new java.util.Date());
        pojo.setModifyTime(new java.util.Date());
        return pojo;
    }

    private static void expectIllegalArgument(Runnable action, String expectedMessagePart) {
        try {
            action.run();
            fail("期望抛出 IllegalArgumentException（包含：" + expectedMessagePart + "）");
        } catch (IllegalArgumentException e) {
            assertNotNull(e.getMessage());
            assertTrue(
                    "异常信息应包含：" + expectedMessagePart + "，实际：" + e.getMessage(),
                    e.getMessage().contains(expectedMessagePart));
        }
    }

    /** 保证未使用的 schema 字段类型解析路径可被编译校验（避免 VO setter 名称变更未被发现）。 */
    @Test
    public void configSchemaExposesDataTypeAndRequiredFlags() {
        LocalPluginPojo openReach = plugin(1L, "openreach", "OpenReach 联网工具", 1L);
        LocalPluginInstallPojo install = install(11L, 1L, "实例", 1, DEFAULT_CONFIG_JSON);
        LocalPluginServiceImpl service =
                service(
                        Collections.singletonList(openReach),
                        Collections.singletonList(install),
                        Collections.<LocalPluginCategoryPojo>emptyList(),
                        Collections.<String>emptyList());

        LocalPluginDetailVo detail = service.detail(11L);
        assertEquals(2, detail.getConfigSchema().size());
        LocalPluginConfigFieldVo baseUrl = detail.getConfigSchema().get(0);
        assertEquals("baseUrl", baseUrl.getName());
        assertEquals("服务地址", baseUrl.getLabel());
        assertEquals(Integer.valueOf(1), baseUrl.getRequired());
        assertEquals(Integer.valueOf(1), baseUrl.getDataTypeValue());
        assertEquals("timeout", detail.getConfigSchema().get(1).getName());
    }
}
