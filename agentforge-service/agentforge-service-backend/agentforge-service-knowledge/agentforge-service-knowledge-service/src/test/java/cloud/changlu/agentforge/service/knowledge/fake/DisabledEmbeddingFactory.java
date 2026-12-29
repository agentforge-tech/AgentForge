package cloud.changlu.agentforge.service.knowledge.fake;

import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;
import cloud.changlu.agentforge.service.knowledge.vector.MilvusVectorStore;

/** 测试用 Embedding 工厂：向量关闭时不应被调用；若被调用则抛出明确错误。 */
public class DisabledEmbeddingFactory extends KnowledgeEmbeddingFactory {

    public DisabledEmbeddingFactory(KnowledgeVectorConfigService vectorConfigService) {
        super(vectorConfigService, null);
    }

    @Override
    public EmbeddingModel getDefaultEmbeddingModel() {
        throw new IllegalStateException("向量能力已关闭，不应调用 Embedding 模型");
    }

    @Override
    public MilvusVectorStore getVectorStore(String collectionName) {
        throw new IllegalStateException("向量能力已关闭，不应访问 Milvus");
    }

    @Override
    public void reset() {
        // no-op
    }
}
