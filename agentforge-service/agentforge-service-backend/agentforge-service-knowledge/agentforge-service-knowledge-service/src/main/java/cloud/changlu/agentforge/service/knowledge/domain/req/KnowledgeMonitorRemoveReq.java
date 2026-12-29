package cloud.changlu.agentforge.service.knowledge.domain.req;

/**
 * 删除监控同步请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeMonitorRemoveReq {

    private Long knowledgeBaseId;
    private String uuid;

    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public String getUuid() {
        return uuid;
    }

    public void setUuid(String uuid) {
        this.uuid = uuid;
    }
}
