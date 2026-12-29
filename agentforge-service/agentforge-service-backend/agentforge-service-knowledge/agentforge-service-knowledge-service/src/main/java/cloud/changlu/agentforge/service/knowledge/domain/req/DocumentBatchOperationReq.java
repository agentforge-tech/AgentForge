package cloud.changlu.agentforge.service.knowledge.domain.req;

import java.util.List;

/**
 * 文档批量操作请求（批量删除/合并内容/查看内容）。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class DocumentBatchOperationReq {

    private Long knowledgeBaseId;
    private List<Long> documentIds;

    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public List<Long> getDocumentIds() {
        return documentIds;
    }

    public void setDocumentIds(List<Long> documentIds) {
        this.documentIds = documentIds;
    }
}
