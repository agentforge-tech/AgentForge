package cloud.changlu.agentforge.service.knowledge.domain.vo;

import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeEmbeddingConfig;
import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeMilvusConfig;

/**
 * 知识库向量化配置返回对象。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeVectorConfigVo {

    public KnowledgeEmbeddingConfig embeddingConfig;
    public boolean hasEmbeddingApiKey;
    private Boolean enabled;
    private KnowledgeMilvusConfig milvusConfig;

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public KnowledgeMilvusConfig getMilvusConfig() {
        return milvusConfig;
    }

    public void setMilvusConfig(KnowledgeMilvusConfig milvusConfig) {
        this.milvusConfig = milvusConfig;
    }
}
