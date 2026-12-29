package cloud.changlu.agentforge.service.knowledge.domain.pojo;

import java.util.Date;

/**
 * 通用知识库持久化对象，对应表 {@code ai_knowledge_base}。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeBasePojo {

    private Long id;
    private String name;
    private String slug;
    private String description;

    /** 知识库类型：CUSTOM / YUQUE */
    private String type;

    /** 来源相关配置 JSON，例如语雀 url + token */
    private String sourceConfig;

    private String icon;

    /** 是否公开：0 非公开、1 公开 */
    private Integer isPublic;

    private Long createUserId;

    /** 关联的向量库集合名称 */
    private String collectionName;

    /** toc 大纲结构 JSON */
    private String toc;

    private Date createTime;
    private Date modifyTime;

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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getSourceConfig() {
        return sourceConfig;
    }

    public void setSourceConfig(String sourceConfig) {
        this.sourceConfig = sourceConfig;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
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

    public String getToc() {
        return toc;
    }

    public void setToc(String toc) {
        this.toc = toc;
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
