package cloud.changlu.agentforge.service.knowledge.domain.vo;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;

import java.util.Date;

/**
 * 自定义知识库文档详情。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class CustomKnowledgeDocumentDetailVo {

    private Long documentId;
    private Long knowledgeBaseId;
    private String title;
    private String uuid;
    private String parentUuid;
    private String type;
    private String content;
    private String originContent;
    private String visitUrl;
    private Integer sortOrder;
    private Date contentUpdatedAt;

    public static CustomKnowledgeDocumentDetailVo from(KnowledgeDocumentPojo pojo) {
        CustomKnowledgeDocumentDetailVo vo = new CustomKnowledgeDocumentDetailVo();
        if (pojo == null) {
            return vo;
        }
        vo.setDocumentId(pojo.getId());
        vo.setKnowledgeBaseId(pojo.getKnowledgeBaseId());
        vo.setTitle(pojo.getName());
        vo.setUuid(pojo.getUuid());
        vo.setParentUuid(pojo.getParentUuid());
        vo.setType(pojo.getType());
        vo.setContent(pojo.getMarkdownContent());
        vo.setOriginContent(pojo.getOriginContent());
        vo.setVisitUrl(pojo.getVisitUrl());
        vo.setSortOrder(pojo.getSortOrder());
        vo.setContentUpdatedAt(pojo.getContentUpdatedAt());
        return vo;
    }

    public Long getDocumentId() {
        return documentId;
    }

    public void setDocumentId(Long documentId) {
        this.documentId = documentId;
    }

    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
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

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getOriginContent() {
        return originContent;
    }

    public void setOriginContent(String originContent) {
        this.originContent = originContent;
    }

    public String getVisitUrl() {
        return visitUrl;
    }

    public void setVisitUrl(String visitUrl) {
        this.visitUrl = visitUrl;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Date getContentUpdatedAt() {
        return contentUpdatedAt;
    }

    public void setContentUpdatedAt(Date contentUpdatedAt) {
        this.contentUpdatedAt = contentUpdatedAt;
    }
}
