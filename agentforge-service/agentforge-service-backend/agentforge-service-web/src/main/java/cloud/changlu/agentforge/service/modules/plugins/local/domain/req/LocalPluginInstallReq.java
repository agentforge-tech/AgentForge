package cloud.changlu.agentforge.service.modules.plugins.local.domain.req;

import java.util.Map;

/** 本地插件安装（创建实例）请求。 */
public class LocalPluginInstallReq {

    /** 实例名称（同一插件可创建多个实例，名称用于在 Agent 配置中区分） */
    private String instanceName;

    /** 初始化配置参数；为空时按定义表 default_config 初始化 */
    private Map<String, Object> pluginConfig;

    public String getInstanceName() {
        return instanceName;
    }

    public void setInstanceName(String instanceName) {
        this.instanceName = instanceName;
    }

    public Map<String, Object> getPluginConfig() {
        return pluginConfig;
    }

    public void setPluginConfig(Map<String, Object> pluginConfig) {
        this.pluginConfig = pluginConfig;
    }
}
