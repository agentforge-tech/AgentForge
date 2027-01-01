package cloud.changlu.agentforge.service.knowledge.service;

import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeVectorConfigMapper;
import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeEmbeddingConfig;
import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeMilvusConfig;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeVectorConfigPojo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeVectorTestVo;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeConstants;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeMilvusEnvironment;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Date;

/**
 * 知识库向量化配置服务。
 *
 * <p>配置持久化在 {@code ai_knowledge_vector_config}，支持运行期修改无需重启：
 *
 * <ul>
 *   <li>{@code knowledge_vector_enabled}：向量化能力总开关
 *   <li>{@code knowledge_milvus_config}：Milvus 连接与集合配置 JSON
 * </ul>
 *
 * <p>首次启动若库中无配置，则由 {@code KnowledgeVectorConfigInitializer} 从 application.yml 初始化写入。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Service
public class KnowledgeVectorConfigService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(KnowledgeVectorConfigService.class);

    private static final String CONFIG_KEY_ENABLED = KnowledgeConstants.CONFIG_KEY_VECTOR_ENABLED;
    private static final String CONFIG_KEY_MILVUS = KnowledgeConstants.CONFIG_KEY_MILVUS_CONFIG;

    private final KnowledgeVectorConfigMapper configMapper;
    private final ObjectMapper objectMapper;
    private final KnowledgeEmbeddingFactory embeddingFactory;
    private final KnowledgeMilvusEnvironment environment;

    public KnowledgeVectorConfigService(
            KnowledgeVectorConfigMapper configMapper,
            ObjectMapper objectMapper,
            // 工厂构造时依赖本服务，仅在重置缓存或测试连接时解析工厂。
            @Lazy KnowledgeEmbeddingFactory embeddingFactory,
            KnowledgeMilvusEnvironment environment) {
        this.configMapper = configMapper;
        this.objectMapper = objectMapper;
        this.embeddingFactory = embeddingFactory;
        this.environment = environment;
    }

    /** 向量化能力总开关是否开启。 */
    public boolean isEnabled() {
        KnowledgeVectorConfigPojo pojo = configMapper.selectByKey(CONFIG_KEY_ENABLED);
        if (pojo == null || !StringUtils.hasText(pojo.getConfigValue())) {
            return false;
        }
        return Boolean.parseBoolean(pojo.getConfigValue().trim());
    }

    /** 设置向量化能力总开关。 */
    public void setEnabled(boolean enabled) {
        saveConfig(CONFIG_KEY_ENABLED, Boolean.toString(enabled), "知识库向量化能力总开关");
    }

    public KnowledgeMilvusConfig getMilvusConfig() {
        KnowledgeVectorConfigPojo pojo = configMapper.selectByKey(CONFIG_KEY_MILVUS);
        if (pojo == null || !StringUtils.hasText(pojo.getConfigValue())) {
            return null;
        }
        try {
            return objectMapper.readValue(pojo.getConfigValue(), KnowledgeMilvusConfig.class);
        } catch (Exception e) {
            throw new IllegalStateException("知识库 Milvus 配置格式错误", e);
        }
    }

    public KnowledgeMilvusConfig requireMilvusConfig() {
        KnowledgeMilvusConfig config = getMilvusConfig();
        validateMilvusConfig(config);
        if (config.getEmbeddingBatchSize() == null) {
            config.setEmbeddingBatchSize(KnowledgeConstants.DEFAULT_EMBEDDING_BATCH_SIZE);
        }
        return config;
    }

    public void validateMilvusConfig(KnowledgeMilvusConfig config) {
        if (config == null
                || !StringUtils.hasText(config.getUri())
                || !StringUtils.hasText(config.getDatabaseName())
                || !StringUtils.hasText(config.getCollectionName())
                || config.getDimension() == null
                || config.getDimension() <= 0) {
            throw new IllegalArgumentException("请先完善知识库 Milvus 地址、默认库、默认集合和向量大小配置");
        }
        Integer batchSize = config.getEmbeddingBatchSize();
        if (batchSize != null
                && (batchSize < 1 || batchSize > KnowledgeConstants.MAX_EMBEDDING_BATCH_SIZE)) {
            throw new IllegalArgumentException(
                    "Embedding 请求批次大小必须在 1 到 "
                            + KnowledgeConstants.MAX_EMBEDDING_BATCH_SIZE
                            + " 之间");
        }
    }

    public KnowledgeEmbeddingConfig getEmbeddingConfig() {
        KnowledgeVectorConfigPojo row =
                configMapper.selectByKey(KnowledgeConstants.CONFIG_KEY_EMBEDDING);
        if (row == null || !StringUtils.hasText(row.getConfigValue())) {
            return null;
        }
        try {
            return objectMapper.readValue(row.getConfigValue(), KnowledgeEmbeddingConfig.class);
        } catch (Exception e) {
            throw new IllegalStateException("知识库 Embedding 配置格式错误", e);
        }
    }

    private void prepareEmbeddingConfig(KnowledgeEmbeddingConfig config, boolean clearApiKey) {
        if (config == null
                || config.provider == null
                || (config.provider != 1 && config.provider != 4 && config.provider != 5)
                || !StringUtils.hasText(config.modelName)
                || !StringUtils.hasText(config.url)) {
            throw new IllegalArgumentException("请填写支持的 Embedding 协议、模型名称和服务地址");
        }
        config.modelName = config.modelName.trim();
        config.url = config.url.trim();
        java.net.URI uri = java.net.URI.create(config.url);
        if (uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null
                || !("https".equalsIgnoreCase(uri.getScheme())
                        || "http".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("请输入有效的 HTTP(S) 服务地址");
        }
        if (config.batchSize == null
                || config.batchSize < 1
                || config.batchSize > KnowledgeConstants.MAX_EMBEDDING_BATCH_SIZE) {
            throw new IllegalArgumentException("Embedding 批次大小必须在 1 到 1000 之间");
        }
        if (clearApiKey) {
            config.apiKey = null;
        } else if (!StringUtils.hasText(config.apiKey)) {
            KnowledgeEmbeddingConfig old = getEmbeddingConfig();
            if (old != null
                    && StringUtils.hasText(old.apiKey)
                    && (!config.url.equals(old.url) || !config.provider.equals(old.provider))) {
                throw new IllegalArgumentException("更换服务地址或协议后请重新填写或清除 API Key");
            }
            config.apiKey = old == null ? null : old.apiKey;
        }
    }

    public void saveEmbeddingConfig(KnowledgeEmbeddingConfig config, boolean clearApiKey) {
        prepareEmbeddingConfig(config, clearApiKey);
        try {
            saveConfig(
                    KnowledgeConstants.CONFIG_KEY_EMBEDDING,
                    objectMapper.writeValueAsString(config),
                    "知识库 Embedding 模型配置");
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("知识库 Embedding 配置序列化失败", e);
        }
        if (embeddingFactory != null) {
            embeddingFactory.resetModel();
        }
    }

    public int getEmbeddingBatchSize() {
        KnowledgeEmbeddingConfig embedding = getEmbeddingConfig();
        if (embedding != null && embedding.batchSize != null) {
            return embedding.batchSize;
        }
        KnowledgeMilvusConfig config = getMilvusConfig();
        if (config == null || config.getEmbeddingBatchSize() == null) {
            return KnowledgeConstants.DEFAULT_EMBEDDING_BATCH_SIZE;
        }
        int batchSize = config.getEmbeddingBatchSize();
        if (batchSize < 1 || batchSize > KnowledgeConstants.MAX_EMBEDDING_BATCH_SIZE) {
            throw new IllegalArgumentException(
                    "Embedding 请求批次大小必须在 1 到 "
                            + KnowledgeConstants.MAX_EMBEDDING_BATCH_SIZE
                            + " 之间");
        }
        return batchSize;
    }

    /** 库中不存在配置时，从 application 配置初始化写入（只维护连接参数，不开启开关）。 */
    public void initializeFromApplicationConfigIfAbsent() {
        if (getMilvusConfig() != null) {
            return;
        }
        KnowledgeMilvusConfig config = new KnowledgeMilvusConfig();
        config.setUri(environment.getMilvusUri());
        config.setDatabaseName(environment.getMilvusDatabaseName());
        config.setCollectionName(environment.getMilvusCollectionName());
        config.setDimension(environment.getMilvusDimension());
        config.setEmbeddingBatchSize(KnowledgeConstants.DEFAULT_EMBEDDING_BATCH_SIZE);
        config.setUsername(environment.getMilvusUsername());
        config.setPassword(environment.getMilvusPassword());
        config.setRetrieveEmbeddingsOnSearch(environment.isMilvusRetrieveEmbeddingsOnSearch());
        config.setIdFieldName(environment.getMilvusIdFieldName());
        config.setTextFieldName(environment.getMilvusTextFieldName());
        config.setMetadataFieldName(environment.getMilvusMetadataFieldName());
        config.setVectorFieldName(environment.getMilvusVectorFieldName());
        if (!StringUtils.hasText(config.getUri())
                || !StringUtils.hasText(config.getDatabaseName())
                || !StringUtils.hasText(config.getCollectionName())
                || config.getDimension() == null
                || config.getDimension() <= 0) {
            LOGGER.info("application 未配置完整 Milvus 参数，跳过 Milvus 配置初始化写入");
            return;
        }
        saveMilvusConfig(config);
    }

    public void saveMilvusConfig(KnowledgeMilvusConfig config) {
        validateMilvusConfig(config);
        if (config.getEmbeddingBatchSize() == null) {
            config.setEmbeddingBatchSize(KnowledgeConstants.DEFAULT_EMBEDDING_BATCH_SIZE);
        }
        try {
            saveConfig(
                    CONFIG_KEY_MILVUS,
                    objectMapper.writeValueAsString(config),
                    "知识库 Milvus 连接与集合配置");
        } catch (Exception e) {
            throw new IllegalStateException("知识库 Milvus 配置序列化失败", e);
        }
        if (embeddingFactory != null) {
            embeddingFactory.reset();
        }
    }

    private void saveConfig(String key, String value, String remark) {
        Date now = new Date();
        KnowledgeVectorConfigPojo existing = configMapper.selectByKey(key);
        KnowledgeVectorConfigPojo pojo = new KnowledgeVectorConfigPojo();
        pojo.setConfigKey(key);
        pojo.setConfigValue(value);
        pojo.setRemark(remark);
        pojo.setModifyTime(now);
        if (existing == null) {
            pojo.setCreateTime(now);
            configMapper.insert(pojo);
        } else {
            configMapper.updateByKey(pojo);
        }
    }

    /** 测试 Milvus 连接。 */
    public KnowledgeVectorTestVo testMilvus() {
        KnowledgeMilvusConfig config = requireMilvusConfig();
        return embeddingFactory.testMilvusConnection(config);
    }

    /** 测试系统 Embedding 模型连通性。 */
    public KnowledgeVectorTestVo testEmbedding() {
        return embeddingFactory.testEmbeddingConnection();
    }

    /** 用表单配置测试模型，不更新已保存配置或模型缓存。 */
    public KnowledgeVectorTestVo testEmbedding(
            KnowledgeEmbeddingConfig config, boolean clearApiKey) {
        prepareEmbeddingConfig(config, clearApiKey);
        return embeddingFactory.testEmbeddingConnection(config);
    }
}
