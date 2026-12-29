package cloud.changlu.agentforge.service.knowledge.domain.pojo;

import java.util.Date;

/**
 * 知识库文档节点持久化对象，对应表 {@code ai_knowledge_document}。
 *
 * <p>统一承载自定义知识库与语雀知识库文档节点；目录节点 {@code type=DIR/TITLE}，文档节点 {@code type=DOC}。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeDocumentPojo {

    private Long id;
    private Long knowledgeBaseId;

    /** 节点名称 */
    private String name;

    private String uuid;
    private String parentUuid;
    private Integer sortOrder;
    private String childUuid;

    /** 节点类型：DOC / DIR / TITLE / LINK */
    private String type;

    private Date createdAt;
    private Date contentUpdatedAt;
    private Date publishedAt;
    private Date firstPublishedAt;

    /** Markdown 正文 */
    private String markdownContent;

    /** 原始内容（例如自定义知识库编辑器原文） */
    private String originContent;

    /** 关联语雀原始知识库ID（仅语雀来源） */
    private Long yuqueBaseId;

    /** 语雀原始 bookId */
    private String bookId;

    private String visitUrl;

    /** 来源类型：CUSTOM / YUQUE */
    private String sourceType;

    private String sourceConfig;

    /** 向量同步状态：0 未同步、1 已同步 */
    private Integer isSyncEmbedding;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUuid() {
        return uuid;
    }

    public void setUuid(String uuid) {
        this.uuid = uuid;
    }

    public String getParentUuid() {
        return parentUuid;
    }

    public void setParentUuid(String parentUuid) {
        this.parentUuid = parentUuid;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getChildUuid() {
        return childUuid;
    }

    public void setChildUuid(String childUuid) {
        this.childUuid = childUuid;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    public Date getContentUpdatedAt() {
        return contentUpdatedAt;
    }

    public void setContentUpdatedAt(Date contentUpdatedAt) {
        this.contentUpdatedAt = contentUpdatedAt;
    }

    public Date getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(Date publishedAt) {
        this.publishedAt = publishedAt;
    }

    public Date getFirstPublishedAt() {
        return firstPublishedAt;
    }

    public void setFirstPublishedAt(Date firstPublishedAt) {
        this.firstPublishedAt = firstPublishedAt;
    }

    public String getMarkdownContent() {
        return markdownContent;
    }

    public void setMarkdownContent(String markdownContent) {
        this.markdownContent = markdownContent;
    }

    public String getOriginContent() {
        return originContent;
    }

    public void setOriginContent(String originContent) {
        this.originContent = originContent;
    }

    public Long getYuqueBaseId() {
        return yuqueBaseId;
    }

    public void setYuqueBaseId(Long yuqueBaseId) {
        this.yuqueBaseId = yuqueBaseId;
    }

    public String getBookId() {
        return bookId;
    }

    public void setBookId(String bookId) {
        this.bookId = bookId;
    }

    public String getVisitUrl() {
        return visitUrl;
    }

    public void setVisitUrl(String visitUrl) {
        this.visitUrl = visitUrl;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public String getSourceConfig() {
        return sourceConfig;
    }

    public void setSourceConfig(String sourceConfig) {
        this.sourceConfig = sourceConfig;
    }

    public Integer getIsSyncEmbedding() {
        return isSyncEmbedding;
    }

    public void setIsSyncEmbedding(Integer isSyncEmbedding) {
        this.isSyncEmbedding = isSyncEmbedding;
    }
}
