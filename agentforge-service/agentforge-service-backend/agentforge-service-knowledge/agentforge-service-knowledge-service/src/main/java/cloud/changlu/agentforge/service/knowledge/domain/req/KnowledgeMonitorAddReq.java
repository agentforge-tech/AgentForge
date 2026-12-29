package cloud.changlu.agentforge.service.knowledge.domain.req;

import java.util.List;

/**
 * 新增监控同步请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeMonitorAddReq {

    private Long knowledgeBaseId;
    private List<String> uuids;

    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public List<String> getUuids() {
        return uuids;
    }

    public void setUuids(List<String> uuids) {
        this.uuids = uuids;
    }
}
