package cloud.changlu.agentforge.service.knowledge.domain.req;

import java.util.List;

/**
 * 知识库批量转让请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeBatchTransferReq {

    private List<Long> knowledgeBaseIds;
    private Long targetUserId;

    public List<Long> getKnowledgeBaseIds() {
        return knowledgeBaseIds;
    }

    public void setKnowledgeBaseIds(List<Long> knowledgeBaseIds) {
        this.knowledgeBaseIds = knowledgeBaseIds;
    }

    public Long getTargetUserId() {
        return targetUserId;
    }

    public void setTargetUserId(Long targetUserId) {
        this.targetUserId = targetUserId;
    }
}
