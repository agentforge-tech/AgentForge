package cloud.changlu.agentforge.service.modules.plugins.local.domain.req;

import java.util.Map;

/** 本地插件实例配置保存请求（plugin_config）。 */
public class LocalPluginConfigReq {

    /** 实例名称，可为空表示不修改实例名 */
    private String instanceName;

    /** 安装参数；未提交的可选项回落 default_config 合并存储 */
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
