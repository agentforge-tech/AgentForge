package cloud.changlu.agentforge.service.knowledge.domain.req;

import java.util.Map;

/**
 * 知识库同步请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeSyncReq {

    /** 目标知识库ID */
    private Long targetKnowledgeId;

    /** 同步类别：FULL / DIRECTORY / DOCUMENT */
    private String syncType;

    /** 同步配置，目录同步 uuids 等 */
    private Map<String, Object> syncConfig;

    public Long getTargetKnowledgeId() {
        return targetKnowledgeId;
    }

    public void setTargetKnowledgeId(Long targetKnowledgeId) {
        this.targetKnowledgeId = targetKnowledgeId;
    }

    public String getSyncType() {
        return syncType;
    }

    public void setSyncType(String syncType) {
        this.syncType = syncType;
    }

    public Map<String, Object> getSyncConfig() {
        return syncConfig;
    }

    public void setSyncConfig(Map<String, Object> syncConfig) {
        this.syncConfig = syncConfig;
    }
}
