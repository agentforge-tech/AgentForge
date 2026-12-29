package cloud.changlu.agentforge.service.knowledge.domain.pojo;

import java.util.Date;

/**
 * 语雀知识库目录增量同步监控持久化对象，对应表 {@code ai_knowledge_yuque_monitor_sync}。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeYuqueMonitorSyncPojo {

    private Long id;

    /** 监控目录名称，便于页面展示 */
    private String monitorDirctionName;

    /** 监控的目录 uuid */
    private String monitorUuid;

    /** 目标知识库ID */
    private Long knowledgeId;

    /** 监控开关：0 关闭、1 开启 */
    private Integer monitorStatus;

    /** 最后一次成功同步时间 */
    private Date lastSyncTime;

    private Date createTime;
    private Date modifyTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getMonitorDirctionName() {
        return monitorDirctionName;
    }

    public void setMonitorDirctionName(String monitorDirctionName) {
        this.monitorDirctionName = monitorDirctionName;
    }

    public String getMonitorUuid() {
        return monitorUuid;
    }

    public void setMonitorUuid(String monitorUuid) {
        this.monitorUuid = monitorUuid;
    }

    public Long getKnowledgeId() {
        return knowledgeId;
    }

    public void setKnowledgeId(Long knowledgeId) {
        this.knowledgeId = knowledgeId;
    }

    public Integer getMonitorStatus() {
        return monitorStatus;
    }

    public void setMonitorStatus(Integer monitorStatus) {
        this.monitorStatus = monitorStatus;
    }

    public Date getLastSyncTime() {
        return lastSyncTime;
    }

    public void setLastSyncTime(Date lastSyncTime) {
        this.lastSyncTime = lastSyncTime;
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
