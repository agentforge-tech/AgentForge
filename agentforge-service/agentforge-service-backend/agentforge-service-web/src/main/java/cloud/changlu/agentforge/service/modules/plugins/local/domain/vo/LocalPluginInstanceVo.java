package cloud.changlu.agentforge.service.modules.plugins.local.domain.vo;

import java.util.Date;

/**
 * 我的本地插件卡片：用户创建的插件实例（{@code ai_plugin_local_install}）+ 所属定义信息。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalPluginInstanceVo {

    /** 实例ID（ai_plugin_local_install.id） */
    private Long id;

    private Long pluginId;
    private String pluginCode;
    private String pluginName;
    private String description;
    private String icon;
    private Long categoryId;
    private String instanceName;
    private Integer status;

    /** 工具总数（定义表 tools JSON 项数） */
    private int toolCount;

    /** 绑定该实例的 Agent 数 */
    private int agentBindCount;

    /** 是否需要安装初始化参数 */
    private boolean hasParam;

    private Date createTime;
    private Date modifyTime;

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

    public String getPluginCode() {
        return pluginCode;
    }

    public void setPluginCode(String pluginCode) {
        this.pluginCode = pluginCode;
    }

    public String getPluginName() {
        return pluginName;
    }

    public void setPluginName(String pluginName) {
        this.pluginName = pluginName;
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

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public int getToolCount() {
        return toolCount;
    }

    public void setToolCount(int toolCount) {
        this.toolCount = toolCount;
    }

    public int getAgentBindCount() {
        return agentBindCount;
    }

    public void setAgentBindCount(int agentBindCount) {
        this.agentBindCount = agentBindCount;
    }

    public boolean isHasParam() {
        return hasParam;
    }

    public void setHasParam(boolean hasParam) {
        this.hasParam = hasParam;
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
