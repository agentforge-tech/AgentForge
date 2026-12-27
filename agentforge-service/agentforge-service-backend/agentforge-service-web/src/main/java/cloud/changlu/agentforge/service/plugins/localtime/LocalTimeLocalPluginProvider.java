package cloud.changlu.agentforge.service.plugins.localtime;

import cloud.changlu.agentforge.service.modules.plugins.local.support.LocalPluginProvider;

import java.util.Map;

/**
 * 本地时间插件 Provider：无参插件，忽略安装参数直接创建工具实例。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalTimeLocalPluginProvider implements LocalPluginProvider {

    @Override
    public Object createTools(Map<String, Object> pluginConfig) {
        // 无参插件（config_schema = NULL）由装配侧传空 Map
        return new LocalTimeTools();
    }
}
