package cloud.changlu.agentforge.service.modules.plugins.local.support;

import java.util.Map;

/**
 * 本地插件实例化 SPI：按安装配置构建含 {@code @Tool} 方法的工具实例。
 *
 * <p>注入入口统一为 {@link #createTools(Map)}：入参就是用户安装时初始化好的参数（{@code
 * ai_plugin_local_install.plugin_config} 解析后的 Map），不为每个插件定义专属配置类型，也不读取全局配置。
 *
 * @author changlu
 * @since 2026-12-25
 */
public interface LocalPluginProvider {

    /**
     * 返回携带 {@code @Tool} 注解方法的工具实例（一个插件映射多个工具）。
     *
     * <p>入参由调用方保证非 null：无参插件（{@code config_schema} 为 NULL）传空 Map。value 为 JSON 解析出的原始类型（String /
     * Number / Boolean / List / Map），不做隐式强转，类型转换与校验由 Provider 负责。
     *
     * @param pluginConfig 安装时初始化的插件参数（不修改）
     * @return 工具实例，交给 {@code LocalToolFactory} 扫描 {@code @Tool} 方法
     */
    Object createTools(Map<String, Object> pluginConfig);
}
