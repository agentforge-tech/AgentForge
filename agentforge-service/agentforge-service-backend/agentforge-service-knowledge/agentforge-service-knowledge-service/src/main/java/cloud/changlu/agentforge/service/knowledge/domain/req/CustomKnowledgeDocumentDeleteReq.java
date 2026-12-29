package cloud.changlu.agentforge.service.knowledge.domain.req;

/**
 * 删除自定义知识库文档请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class CustomKnowledgeDocumentDeleteReq {

    private Long knowledgeBaseId;
    private Long documentId;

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
}
