package cloud.changlu.agentforge.service.knowledge.domain.req;

/**
 * 新增自定义知识库目录请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class CustomKnowledgeDocumentAddDirReq {

    private Long knowledgeBaseId;
    private String title;
    private String parentUuid;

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

    public String getParentUuid() {
        return parentUuid;
    }

    public void setParentUuid(String parentUuid) {
        this.parentUuid = parentUuid;
    }
}
