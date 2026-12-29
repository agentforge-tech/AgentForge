package cloud.changlu.agentforge.service.modules.knowledge;

import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.model.registry.LlmFactory;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeConstants;
import cloud.changlu.agentforge.service.knowledge.vector.EmbeddingModelProvider;
import cloud.changlu.agentforge.service.modules.model.dao.ModelConfigMapper;
import cloud.changlu.agentforge.service.modules.model.domain.ModelConfigPojo;
import cloud.changlu.agentforge.service.modules.model.domain.req.ModelConfigQueryReq;
import cloud.changlu.agentforge.service.modules.model.domain.transfer.ModelConfigTransfer;
import cloud.changlu.agentforge.service.modules.model.enums.LlmModelTypeEnum;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 系统内置 Embedding 模型提供者：从 {@code ai_model_config} 中读取 embedding 类型的系统内置模型， 通过框架 {@link
 * LlmFactory#buildEmbeddingModel} 构建 EmbeddingModel。
 *
 * <p>优先查找名称等于「系统内置embedding模型」的记录，其次回退到第一条 embedding 模型记录。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Component
public class ModelConfigEmbeddingModelProvider implements EmbeddingModelProvider {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(ModelConfigEmbeddingModelProvider.class);

    private final ModelConfigMapper modelConfigMapper;

    public ModelConfigEmbeddingModelProvider(ModelConfigMapper modelConfigMapper) {
        this.modelConfigMapper = modelConfigMapper;
    }

    @Override
    public EmbeddingModel getDefaultEmbeddingModel() {
        ModelConfigQueryReq query = new ModelConfigQueryReq();
        query.setModelType(Integer.valueOf(LlmModelTypeEnum.EMBEDDING.getCode()));
        List<ModelConfigPojo> models = modelConfigMapper.selectList(query);
        if (models == null || models.isEmpty()) {
            return null;
        }
        ModelConfigPojo selected = null;
        for (ModelConfigPojo model : models) {
            if (KnowledgeConstants.SYSTEM_EMBEDDING_MODEL_NAME.equals(model.getName())) {
                selected = model;
                break;
            }
        }
        if (selected == null) {
            selected = models.get(0);
        }
        LOGGER.debug(
                "使用 embedding 模型: id={}, name={}, modelname={}",
                selected.getId(),
                selected.getName(),
                selected.getModelname());
        return LlmFactory.buildEmbeddingModel(ModelConfigTransfer.toBasicConfig(selected));
    }
}
