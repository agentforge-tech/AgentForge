package cloud.changlu.agentforge.service.modules.knowledge;

import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeEmbeddingConfig;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.vector.EmbeddingModelProvider;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;

import org.springframework.stereotype.Component;

/** 文档索引、检索和连通性测试统一使用知识库专属配置。 */
@Component
public class ModelConfigEmbeddingModelProvider implements EmbeddingModelProvider {
    private final KnowledgeVectorConfigService configService;

    public ModelConfigEmbeddingModelProvider(KnowledgeVectorConfigService configService) {
        this.configService = configService;
    }

    @Override
    public EmbeddingModel getDefaultEmbeddingModel() {
        KnowledgeEmbeddingConfig config = configService.getEmbeddingConfig();
        if (config == null) {
            return null;
        }
        return KnowledgeEmbeddingFactory.buildConfiguredModel(config);
    }
}
