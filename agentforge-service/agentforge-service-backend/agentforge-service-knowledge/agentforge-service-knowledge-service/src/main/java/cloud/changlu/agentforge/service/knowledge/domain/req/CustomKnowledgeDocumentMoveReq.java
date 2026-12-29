package cloud.changlu.agentforge.service.knowledge.domain.req;

/**
 * 自定义知识库文档拖拽移动请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class CustomKnowledgeDocumentMoveReq {

    private Long knowledgeBaseId;
    private String sourceUuid;
    private String targetUuid;

    /** 拖拽位置：before / after / inner */
    private String dropType;

    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public String getSourceUuid() {
        return sourceUuid;
    }

    public void setSourceUuid(String sourceUuid) {
        this.sourceUuid = sourceUuid;
    }

    public String getTargetUuid() {
        return targetUuid;
    }

    public void setTargetUuid(String targetUuid) {
        this.targetUuid = targetUuid;
    }

    public String getDropType() {
        return dropType;
    }

    public void setDropType(String dropType) {
        this.dropType = dropType;
    }
}
