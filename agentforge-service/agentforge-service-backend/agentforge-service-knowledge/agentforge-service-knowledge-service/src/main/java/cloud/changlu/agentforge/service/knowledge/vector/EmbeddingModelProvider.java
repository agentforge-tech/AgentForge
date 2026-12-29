package cloud.changlu.agentforge.service.knowledge.vector;

import cloud.changlu.agentforge.model.embedding.EmbeddingModel;

/**
 * 知识库系统 Embedding 模型提供者扩展点。
 *
 * <p>平台宿主应用接入「系统内置 embedding 模型」配置后，声明同类型 Bean 即可覆盖默认实现。
 *
 * @author changlu
 * @since 2026-12-27
 */
public interface EmbeddingModelProvider {

    /**
     * 构建默认（系统内置）Embedding 模型。
     *
     * @return EmbeddingModel，可能为 null（表示尚未配置系统 embedding 模型）
     */
    EmbeddingModel getDefaultEmbeddingModel();
}
