package cloud.changlu.agentforge.service.modules.plugins.local.domain.pojo;

import java.util.Date;

/**
 * 本地插件用户安装（插件实例）持久化对象，对应表 {@code ai_plugin_local_install}。
 *
 * <p>同一插件可创建多个实例（初始化配置不同），{@code plugin_config} 统一管理该实例的安装参数。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalPluginInstallPojo {

    private Long id;
    private Long pluginId;
    private String instanceName;
    private Long createUserId;
    private String pluginConfig;
    private Integer status;
    private Integer isDeleted;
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

    public String getInstanceName() {
        return instanceName;
    }

    public void setInstanceName(String instanceName) {
        this.instanceName = instanceName;
    }

    public Long getCreateUserId() {
        return createUserId;
    }

    public void setCreateUserId(Long createUserId) {
        this.createUserId = createUserId;
    }

    public String getPluginConfig() {
        return pluginConfig;
    }

    public void setPluginConfig(String pluginConfig) {
        this.pluginConfig = pluginConfig;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getIsDeleted() {
        return isDeleted;
    }

    public void setIsDeleted(Integer isDeleted) {
        this.isDeleted = isDeleted;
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
