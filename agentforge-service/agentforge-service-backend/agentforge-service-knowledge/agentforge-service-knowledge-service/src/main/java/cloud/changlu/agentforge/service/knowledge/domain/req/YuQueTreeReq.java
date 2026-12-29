package cloud.changlu.agentforge.service.knowledge.domain.req;

/**
 * 语雀知识库目录树请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class YuQueTreeReq {

    private Long knowledgeBaseId;
    private boolean isForce;

    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public boolean isForce() {
        return isForce;
    }

    public void setForce(boolean force) {
        isForce = force;
    }
}
