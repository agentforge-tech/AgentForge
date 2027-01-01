package cloud.changlu.agentforge.service.knowledge.domain.config;

/** 知识库独立模型参数。API 返回副本，不回传密钥。 */
public class KnowledgeEmbeddingConfig {
    public Integer provider;
    public String url;
    public String modelName;
    public String apiKey;
    public Integer batchSize;

    public KnowledgeEmbeddingConfig withoutSecret() {
        KnowledgeEmbeddingConfig copy = new KnowledgeEmbeddingConfig();
        copy.provider = provider;
        copy.url = url;
        copy.modelName = modelName;
        copy.batchSize = batchSize;
        return copy;
    }
}
