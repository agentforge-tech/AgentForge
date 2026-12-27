package cloud.changlu.agentforge.service.modules.plugins.local.support;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本地插件实例工厂：按 {@code impl}（Provider 全类路径）与安装参数创建工具实例，并做实例缓存。
 *
 * <p>实例化顺序：Spring 容器 {@code getBean(Class)} → 无参反射 → 失败抛 {@link LocalPluginException}。 缓存 key
 * 为插件实例ID（{@code ai_plugin_local_install.id}），缓存内容只存工具实例；工具表 （{@code
 * ToolSpecification/ToolExecutor}）仍每次由 {@code LocalToolFactory} 构建，保证思考参数注入等开关实时生效。
 *
 * @author changlu
 * @since 2026-12-25
 */
@Component
public class LocalPluginInstanceFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger(LocalPluginInstanceFactory.class);

    /** impl 类名前缀白名单：只允许内置插件包下的类被实例化 */
    private static final String IMPL_PACKAGE_PREFIX = "cloud.changlu.agentforge.service.plugins.";

    private final ApplicationContext applicationContext;

    /** key = 插件实例ID（install.id） */
    private final Map<Long, Object> instanceCache = new ConcurrentHashMap<Long, Object>();

    public LocalPluginInstanceFactory(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    /**
     * 获取（或创建）插件实例。
     *
     * @param instanceId 插件实例ID（install.id），用于缓存定位
     * @param impl Provider 全类路径（定义表 {@code ai_plugin_local.impl}）
     * @param pluginConfig 安装时初始化的参数（无参插件传空 Map，不可为 null）
     * @return 含 {@code @Tool} 方法的工具实例
     */
    public Object getOrCreate(Long instanceId, String impl, Map<String, Object> pluginConfig) {
        Object cached = instanceCache.get(instanceId);
        if (cached != null) {
            return cached;
        }
        Object instance =
                create(
                        impl,
                        pluginConfig == null
                                ? Collections.<String, Object>emptyMap()
                                : pluginConfig);
        instanceCache.put(instanceId, instance);
        return instance;
    }

    /**
     * 创建工具实例（不走缓存）。
     *
     * @param impl Provider 全类路径
     * @param pluginConfig 安装时初始化的参数（非 null）
     * @return 工具实例
     */
    public Object create(String impl, Map<String, Object> pluginConfig) {
        LocalPluginProvider provider = resolveProvider(impl);
        try {
            Object tools = provider.createTools(pluginConfig);
            if (tools == null) {
                throw new LocalPluginException("本地插件 Provider 返回空工具实例: " + impl);
            }
            return tools;
        } catch (LocalPluginException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new LocalPluginException("本地插件实例化失败: " + impl + "，" + e.getMessage(), e);
        }
    }

    /** 失效单个插件实例缓存（配置保存、停用、卸载后调用）。 */
    public void evict(Long instanceId) {
        if (instanceId != null) {
            instanceCache.remove(instanceId);
        }
    }

    /** 清空全部插件实例缓存。 */
    public void evictAll() {
        instanceCache.clear();
    }

    private LocalPluginProvider resolveProvider(String impl) {
        if (impl == null || impl.trim().isEmpty()) {
            throw new LocalPluginException("本地插件 impl 不能为空");
        }
        String className = impl.trim();
        if (!className.startsWith(IMPL_PACKAGE_PREFIX)) {
            throw new LocalPluginException("本地插件 impl 不在允许的包路径内: " + className);
        }
        Class<?> implClass = loadImplClass(className);
        if (!LocalPluginProvider.class.isAssignableFrom(implClass)) {
            throw new LocalPluginException("本地插件 impl 必须实现 LocalPluginProvider: " + className);
        }
        LocalPluginProvider provider = fromSpring(implClass);
        if (provider != null) {
            return provider;
        }
        try {
            return (LocalPluginProvider) implClass.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new LocalPluginException("本地插件 Provider 实例化失败: " + className, e);
        }
    }

    /**
     * 加载 Provider 实现类，失败时按「原样 → 插入 provider 子包」回退。
     *
     * <p>兼容早期把 Provider 放在插件根包、后来下沉到 {@code provider} 子包的历史数据，避免旧库直接报「impl 类不存在」。
     */
    private Class<?> loadImplClass(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException ignored) {
            String relocated = relocateToProviderPackage(className);
            if (relocated != null) {
                try {
                    Class<?> relocatedClass = Class.forName(relocated);
                    LOGGER.warn(
                            "[LOCAL-PLUGIN] impl relocated: {} -> {}，请执行增量 SQL 修正 ai_plugin_local.impl",
                            className,
                            relocated);
                    return relocatedClass;
                } catch (ClassNotFoundException e) {
                    throw new LocalPluginException("本地插件 impl 类不存在: " + className, e);
                }
            }
            throw new LocalPluginException("本地插件 impl 类不存在: " + className, ignored);
        }
    }

    /**
     * 把 {@code ...plugins.<code>.<Class>} 推断为 {@code ...plugins.<code>.provider.<Class>}。
     *
     * <p>只做一层子包推断：类名最后一段保持不变，末级包名前插入 {@code provider}。无法推断时返回 {@code null}。
     */
    private String relocateToProviderPackage(String className) {
        int classSeparator = className.lastIndexOf('.');
        if (classSeparator <= 0) {
            return null;
        }
        String packageName = className.substring(0, classSeparator);
        String simpleClassName = className.substring(classSeparator + 1);
        if (packageName.endsWith(".provider")) {
            return null;
        }
        return packageName + ".provider." + simpleClassName;
    }

    /** Spring 容器优先（支持 Provider 依赖注入），容器中没有该 Bean 时回落无参反射。 */
    private LocalPluginProvider fromSpring(Class<?> implClass) {
        if (applicationContext == null) {
            return null;
        }
        try {
            Object bean = applicationContext.getBean(implClass);
            if (bean instanceof LocalPluginProvider) {
                return (LocalPluginProvider) bean;
            }
            return null;
        } catch (NoSuchBeanDefinitionException e) {
            LOGGER.debug(
                    "[LOCAL-PLUGIN] no spring bean for {}, fallback to reflection",
                    implClass.getName());
            return null;
        }
    }
}
