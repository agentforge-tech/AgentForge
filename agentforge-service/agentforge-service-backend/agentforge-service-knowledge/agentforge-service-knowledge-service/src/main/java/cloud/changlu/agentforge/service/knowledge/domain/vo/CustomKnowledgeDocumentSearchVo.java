package cloud.changlu.agentforge.service.knowledge.domain.vo;

import java.util.Date;

/**
 * 自定义知识库文档搜索结果。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class CustomKnowledgeDocumentSearchVo {

    private Long documentId;
    private String uuid;
    private String parentUuid;
    private String title;
    private String snippet;
    private Date contentUpdatedAt;

    public Long getDocumentId() {
        return documentId;
    }

    public void setDocumentId(Long documentId) {
        this.documentId = documentId;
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

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSnippet() {
        return snippet;
    }

    public void setSnippet(String snippet) {
        this.snippet = snippet;
    }

    public Date getContentUpdatedAt() {
        return contentUpdatedAt;
    }

    public void setContentUpdatedAt(Date contentUpdatedAt) {
        this.contentUpdatedAt = contentUpdatedAt;
    }
}
