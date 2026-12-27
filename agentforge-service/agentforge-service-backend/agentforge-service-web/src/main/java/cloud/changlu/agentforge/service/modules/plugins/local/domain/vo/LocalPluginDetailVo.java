package cloud.changlu.agentforge.service.modules.plugins.local.domain.vo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本地插件实例详情：定义 + 工具组（含当前开关态）+ 参数声明 + 当前安装参数。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalPluginDetailVo {

    /** 插件实例ID（install.id） */
    private Long id;

    private Long pluginId;
    private String code;
    private String name;
    private String description;
    private String icon;
    private String version;
    private Long categoryId;
    private String instanceName;

    /** 是否已安装（存在未删除的实例） */
    private boolean installed;

    /** 实例状态：0停用 1启用 */
    private Integer status;

    private boolean hasParam;

    /** 当前生效的安装参数（无参插件为空对象） */
    private Map<String, Object> pluginConfig = new LinkedHashMap<String, Object>();

    /** 定义表默认安装参数 */
    private Map<String, Object> defaultConfig = new LinkedHashMap<String, Object>();

    /** 安装参数声明（无参插件为空列表） */
    private List<LocalPluginConfigFieldVo> configSchema = new ArrayList<LocalPluginConfigFieldVo>();

    /** 工具组（含当前开关态） */
    private List<LocalPluginToolVo> tools = new ArrayList<LocalPluginToolVo>();

    private int agentBindCount;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPluginId() {
        return pluginId;
    }

    public void setPluginId(Long pluginId) {
        this.pluginId = pluginId;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getInstanceName() {
        return instanceName;
    }

    public void setInstanceName(String instanceName) {
        this.instanceName = instanceName;
    }

    public boolean isInstalled() {
        return installed;
    }

    public void setInstalled(boolean installed) {
        this.installed = installed;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public boolean isHasParam() {
        return hasParam;
    }

    public void setHasParam(boolean hasParam) {
        this.hasParam = hasParam;
    }

    public Map<String, Object> getPluginConfig() {
        return pluginConfig;
    }

    public void setPluginConfig(Map<String, Object> pluginConfig) {
        this.pluginConfig =
                pluginConfig == null ? new LinkedHashMap<String, Object>() : pluginConfig;
    }

    public Map<String, Object> getDefaultConfig() {
        return defaultConfig;
    }

    public void setDefaultConfig(Map<String, Object> defaultConfig) {
        this.defaultConfig =
                defaultConfig == null ? new LinkedHashMap<String, Object>() : defaultConfig;
    }

    public List<LocalPluginConfigFieldVo> getConfigSchema() {
        return configSchema;
    }

    public void setConfigSchema(List<LocalPluginConfigFieldVo> configSchema) {
        this.configSchema =
                configSchema == null ? new ArrayList<LocalPluginConfigFieldVo>() : configSchema;
    }

    public List<LocalPluginToolVo> getTools() {
        return tools;
    }

    public void setTools(List<LocalPluginToolVo> tools) {
        this.tools = tools == null ? new ArrayList<LocalPluginToolVo>() : tools;
    }

    public int getAgentBindCount() {
        return agentBindCount;
    }

    public void setAgentBindCount(int agentBindCount) {
        this.agentBindCount = agentBindCount;
    }
}
