package cloud.changlu.agentforge.service.modules.plugins.local.domain.vo;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 插件市场卡片：内置插件定义（{@code ai_plugin_local}）+ 已创建实例数。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalPluginVo {

    private Long id;
    private String code;
    private String name;
    private String description;
    private String icon;
    private String version;
    private Long categoryId;
    private String categoryName;
    private String categoryIcon;
    private Integer status;
    private Integer sortOrder;

    /** 是否需要安装初始化参数（config_schema 非 NULL） */
    private boolean hasParam;

    /** 当前用户已创建实例数 */
    private int createdCount;

    /** 工具组（定义表 tools JSON） */
    private List<LocalPluginToolVo> tools = new ArrayList<LocalPluginToolVo>();

    /** 安装参数声明（定义表 config_schema JSON），无参插件为空列表；安装弹窗渲染配置表单 */
    private List<LocalPluginConfigFieldVo> configSchema = new ArrayList<LocalPluginConfigFieldVo>();

    /** 默认安装参数（定义表 default_config JSON），无参插件为空 Map；安装弹窗预填默认值 */
    private Map<String, Object> defaultConfig = new LinkedHashMap<String, Object>();

    private Date createTime;
    private Date modifyTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getCategoryIcon() {
        return categoryIcon;
    }

    public void setCategoryIcon(String categoryIcon) {
        this.categoryIcon = categoryIcon;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public boolean isHasParam() {
        return hasParam;
    }

    public void setHasParam(boolean hasParam) {
        this.hasParam = hasParam;
    }

    public int getCreatedCount() {
        return createdCount;
    }

    public void setCreatedCount(int createdCount) {
        this.createdCount = createdCount;
    }

    public List<LocalPluginToolVo> getTools() {
        return tools;
    }

    public void setTools(List<LocalPluginToolVo> tools) {
        this.tools = tools == null ? new ArrayList<LocalPluginToolVo>() : tools;
    }

    public List<LocalPluginConfigFieldVo> getConfigSchema() {
        return configSchema;
    }

    public void setConfigSchema(List<LocalPluginConfigFieldVo> configSchema) {
        this.configSchema =
                configSchema == null ? new ArrayList<LocalPluginConfigFieldVo>() : configSchema;
    }

    public Map<String, Object> getDefaultConfig() {
        return defaultConfig;
    }

    public void setDefaultConfig(Map<String, Object> defaultConfig) {
        this.defaultConfig =
                defaultConfig == null ? new LinkedHashMap<String, Object>() : defaultConfig;
    }

    public Date getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Date createTime) {
        this.createTime = createTime;
    }

    public Date getModifyTime() {
        return modifyTime;
    }

    public void setModifyTime(Date modifyTime) {
        this.modifyTime = modifyTime;
    }
}
