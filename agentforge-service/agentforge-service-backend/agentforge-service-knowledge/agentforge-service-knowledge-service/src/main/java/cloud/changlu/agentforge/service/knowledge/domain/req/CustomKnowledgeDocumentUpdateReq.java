package cloud.changlu.agentforge.service.knowledge.domain.req;

/**
 * 更新自定义知识库文档请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class CustomKnowledgeDocumentUpdateReq {

    private Long knowledgeBaseId;
    private Long documentId;
    private String title;
    private String parentUuid;
    private String content;
    private String originContent;

    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public Long getDocumentId() {
        return documentId;
    }

    public void setDocumentId(Long documentId) {
        this.documentId = documentId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getParentUuid() {
        return parentUuid;
    }

    public void setParentUuid(String parentUuid) {
        this.parentUuid = parentUuid;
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
}
