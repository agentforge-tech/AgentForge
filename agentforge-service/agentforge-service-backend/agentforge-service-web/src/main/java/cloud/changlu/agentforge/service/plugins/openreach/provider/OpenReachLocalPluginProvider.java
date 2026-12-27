package cloud.changlu.agentforge.service.plugins.openreach.provider;

import cloud.changlu.agentforge.model.http.JdkHttpTransport;
import cloud.changlu.agentforge.service.modules.plugins.local.support.LocalPluginException;
import cloud.changlu.agentforge.service.modules.plugins.local.support.LocalPluginProvider;
import cloud.changlu.agentforge.service.plugins.openreach.client.OpenReachClient;
import cloud.changlu.agentforge.service.plugins.openreach.tools.OpenReachTools;

import java.util.Map;

/**
 * OpenReach 本地插件 Provider：把实例安装参数（{@code baseUrl / timeout}）装配成 {@link OpenReachTools}。
 *
 * <p>参数来自 {@code ai_plugin_local_install.plugin_config}，key 与种子 {@code config_schema[].name} 对齐； 值为
 * JSON 原始类型，字符串取值后由本类做校验与类型转换。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class OpenReachLocalPluginProvider implements LocalPluginProvider {

    private static final String USER_AGENT = "agentforge-service/1.0.0";

    @Override
    public Object createTools(Map<String, Object> pluginConfig) {
        String baseUrl = String.valueOf(pluginConfig.getOrDefault("baseUrl", "")).trim();
        if (baseUrl.isEmpty()) {
            throw new LocalPluginException("openreach.baseUrl 不能为空");
        }
        // timeout 目前由 HttpTransport 承载，JdkHttpTransport 仅支持 userAgent 构造，暂不生效；
        // 保留参数读取以便后续扩展超时实现，同时校验格式避免脏数据流入。
        Object rawTimeout = pluginConfig.getOrDefault("timeout", "");
        String timeoutText = rawTimeout == null ? "" : String.valueOf(rawTimeout).trim();
        if (!timeoutText.isEmpty()) {
            try {
                int timeout = Integer.parseInt(timeoutText);
                if (timeout <= 0) {
                    throw new LocalPluginException("openreach.timeout 必须为正整数");
                }
            } catch (NumberFormatException e) {
                throw new LocalPluginException("openreach.timeout 必须为整数：" + timeoutText, e);
            }
        }
        OpenReachClient client = new OpenReachClient(baseUrl, new JdkHttpTransport(USER_AGENT));
        return new OpenReachTools(client);
    }
}
