package cloud.changlu.agentforge.service.knowledge.domain.vo;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;

import java.util.Date;
import java.util.List;

/**
 * 知识库信息返回对象。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeInfoVo {

    private Long id;
    private String name;
    private String slug;
    private String type;
    private String description;
    private Integer isPublic;
    private Long createUserId;
    private String collectionName;

    /** 语雀知识库配置脱敏后的 JSON（token 已做掩码） */
    private String sourceConfig;

    private Integer documentCount;
    private Date createTime;
    private Date modifyTime;

    /** 关联的监控目录 */
    private List<KnowledgeYuqueMonitorSyncPojo> monitors;

    public static KnowledgeInfoVo from(KnowledgeBasePojo pojo) {
        KnowledgeInfoVo vo = new KnowledgeInfoVo();
        if (pojo == null) {
            return vo;
        }
        vo.setId(pojo.getId());
        vo.setName(pojo.getName());
        vo.setSlug(pojo.getSlug());
        vo.setType(pojo.getType());
        vo.setDescription(pojo.getDescription());
        vo.setIsPublic(pojo.getIsPublic());
        vo.setCreateUserId(pojo.getCreateUserId());
        vo.setCollectionName(pojo.getCollectionName());
        vo.setSourceConfig(pojo.getSourceConfig());
        vo.setCreateTime(pojo.getCreateTime());
        vo.setModifyTime(pojo.getModifyTime());
        return vo;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Integer isPublic) {
        this.isPublic = isPublic;
    }

    public Long getCreateUserId() {
        return createUserId;
    }

    public void setCreateUserId(Long createUserId) {
        this.createUserId = createUserId;
    }

    public String getCollectionName() {
        return collectionName;
    }

    public void setCollectionName(String collectionName) {
        this.collectionName = collectionName;
    }

    public String getSourceConfig() {
        return sourceConfig;
    }

    public void setSourceConfig(String sourceConfig) {
        this.sourceConfig = sourceConfig;
    }

    public Integer getDocumentCount() {
        return documentCount;
    }

    public void setDocumentCount(Integer documentCount) {
        this.documentCount = documentCount;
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

    public List<KnowledgeYuqueMonitorSyncPojo> getMonitors() {
        return monitors;
    }

    public void setMonitors(List<KnowledgeYuqueMonitorSyncPojo> monitors) {
        this.monitors = monitors;
    }
}
