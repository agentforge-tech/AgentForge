package cloud.changlu.agentforge.service.modules.plugins.local.support;

import cloud.changlu.agentforge.service.plugins.localtime.LocalTimeTools;

import org.junit.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * 本地插件实例工厂验证：旧 impl 类路径兼容、非法路径拒绝与实例缓存复用。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class LocalPluginInstanceFactoryTest {

    private static final String LOCAL_TIME_IMPL =
            "cloud.changlu.agentforge.service.plugins.localtime.LocalTimeLocalPluginProvider";

    /** 早期种子 SQL 写入的 OpenReach 旧类路径（缺少 provider 子包）。 */
    private static final String LEGACY_OPENREACH_IMPL =
            "cloud.changlu.agentforge.service.plugins.openreach.OpenReachLocalPluginProvider";

    private static final String OPENREACH_IMPL =
            "cloud.changlu.agentforge.service.plugins.openreach.provider.OpenReachLocalPluginProvider";

    private static final Map<String, Object> OPENREACH_CONFIG =
            Collections.<String, Object>singletonMap("baseUrl", "https://openreach.example.com");

    @Test
    public void resolvesLegacyImplAliasToCurrentClass() {
        LocalPluginInstanceFactory factory = new LocalPluginInstanceFactory(null);

        Object tools = factory.create(LEGACY_OPENREACH_IMPL, OPENREACH_CONFIG);

        assertNotNull("旧 impl 路径应经 provider 子包回退后成功实例化", tools);
        assertTrue(
                "旧 impl 应解析到现行 Provider 生成的工具实例",
                tools.getClass().getName().contains("OpenReachTools"));
    }

    @Test
    public void createsToolsForCurrentImpl() {
        LocalPluginInstanceFactory factory = new LocalPluginInstanceFactory(null);

        Object tools = factory.create(OPENREACH_IMPL, OPENREACH_CONFIG);

        assertNotNull(tools);
    }

    @Test
    public void rejectsImplOutsideAllowedPackage() {
        LocalPluginInstanceFactory factory = new LocalPluginInstanceFactory(null);
        try {
            factory.create("java.lang.String", Collections.<String, Object>emptyMap());
            fail("包路径白名单外的 impl 必须被拒绝");
        } catch (LocalPluginException e) {
            assertTrue(e.getMessage().contains("不在允许的包路径内"));
        }
    }

    @Test
    public void reportsMissingImplClassClearly() {
        LocalPluginInstanceFactory factory = new LocalPluginInstanceFactory(null);
        try {
            factory.create(
                    "cloud.changlu.agentforge.service.plugins.ghost.GhostProvider",
                    Collections.<String, Object>emptyMap());
            fail("不存在的 impl 类必须抛出异常");
        } catch (LocalPluginException e) {
            assertTrue(e.getMessage().contains("impl 类不存在"));
        }
    }

    @Test
    public void reusesCachedInstanceById() {
        LocalPluginInstanceFactory factory = new LocalPluginInstanceFactory(null);

        Object first =
                factory.getOrCreate(1L, LOCAL_TIME_IMPL, Collections.<String, Object>emptyMap());
        Object second =
                factory.getOrCreate(1L, LOCAL_TIME_IMPL, Collections.<String, Object>emptyMap());

        assertTrue("同一实例ID应命中缓存", first == second);
        assertTrue("localtime 插件应生成对应工具实例", first instanceof LocalTimeTools);

        factory.evict(1L);
        Object third =
                factory.getOrCreate(1L, LOCAL_TIME_IMPL, Collections.<String, Object>emptyMap());
        assertTrue("evict 后应重建实例", first != third);
    }
}
