package cloud.changlu.agentforge.service.modules.plugins.local.support;

import cloud.changlu.agentforge.service.common.exception.AgentForgeException;

/**
 * 本地插件异常：实例化失败、安装参数不合法等。
 *
 * <p>Agent 装配期抛出时由 {@code LocalAgentToolLoader} 捕获并降级跳过该插件，不阻断 Agent 构建。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalPluginException extends AgentForgeException {

    /** 本地插件业务错误码 */
    public static final String CODE_LOCAL_PLUGIN = "AGENTFORGE_LOCAL_PLUGIN_ERROR";

    public LocalPluginException(String message) {
        super(CODE_LOCAL_PLUGIN, message);
    }

    public LocalPluginException(String message, Throwable cause) {
        super(CODE_LOCAL_PLUGIN, message, cause);
    }
}
