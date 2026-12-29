package cloud.changlu.agentforge.service.knowledge.vector;

import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.model.embedding.batching.BatchingEmbeddingModel;
import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeMilvusConfig;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeVectorTestVo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 知识库向量化工厂：统一管理 Embedding 模型与 Milvus 向量存储实例。
 *
 * <p>Embedding 模型来自 {@link EmbeddingModelProvider} 扩展点（默认由宿主应用从模型配置表构建系统内置 embedding 模型）； Milvus
 * 连接参数来自 {@link KnowledgeVectorConfigService} 持久化配置，配置变更后调用 {@link #reset()} 使缓存失效。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Component
public class KnowledgeEmbeddingFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger(KnowledgeEmbeddingFactory.class);

    private final KnowledgeVectorConfigService vectorConfigService;
    private final EmbeddingModelProvider embeddingModelProvider;

    private volatile EmbeddingModel defaultEmbeddingModel;
    private volatile MilvusVectorStore defaultMilvusVectorStore;
    private final Map<String, MilvusVectorStore> vectorStoreCache =
            new ConcurrentHashMap<String, MilvusVectorStore>();
    private final Object modelLock = new Object();
    private final Object storeLock = new Object();

    public KnowledgeEmbeddingFactory(
            KnowledgeVectorConfigService vectorConfigService,
            @Autowired(required = false) EmbeddingModelProvider embeddingModelProvider) {
        this.vectorConfigService = vectorConfigService;
        this.embeddingModelProvider = embeddingModelProvider;
    }

    /** 获取系统默认 Embedding 模型（带分批包装），不存在时抛出可读错误。 */
    public EmbeddingModel getDefaultEmbeddingModel() {
        if (defaultEmbeddingModel == null) {
            synchronized (modelLock) {
                if (defaultEmbeddingModel == null) {
                    if (embeddingModelProvider == null) {
                        throw new IllegalStateException(
                                "未配置系统 Embedding 模型提供者（EmbeddingModelProvider），无法进行向量化");
                    }
                    EmbeddingModel raw = embeddingModelProvider.getDefaultEmbeddingModel();
                    if (raw == null) {
                        throw new IllegalStateException(
                                "系统内置 embedding 模型尚未配置，请先在模型配置页面维护 embedding 模型");
                    }
                    int batchSize = vectorConfigService.getEmbeddingBatchSize();
                    defaultEmbeddingModel =
                            raw instanceof BatchingEmbeddingModel
                                    ? raw
                                    : new BatchingEmbeddingModel(raw, batchSize);
                }
            }
        }
        return defaultEmbeddingModel;
    }

    /** 获取默认 Milvus 向量存储。 */
    public MilvusVectorStore getDefaultVectorStore() {
        if (defaultMilvusVectorStore == null) {
            synchronized (storeLock) {
                if (defaultMilvusVectorStore == null) {
                    KnowledgeMilvusConfig config = vectorConfigService.requireMilvusConfig();
                    defaultMilvusVectorStore = new MilvusVectorStore(config);
                }
            }
        }
        return defaultMilvusVectorStore;
    }

    /** 按集合获取（缓存）Milvus 向量存储；集合维度与配置一致。 */
    public MilvusVectorStore getVectorStore(String collectionName) {
        if (collectionName == null || collectionName.trim().isEmpty()) {
            return getDefaultVectorStore();
        }
        MilvusVectorStore cached = vectorStoreCache.get(collectionName);
        if (cached != null) {
            return cached;
        }
        synchronized (storeLock) {
            cached = vectorStoreCache.get(collectionName);
            if (cached == null) {
                KnowledgeMilvusConfig config = vectorConfigService.requireMilvusConfig();
                cached = new MilvusVectorStore(config);
                vectorStoreCache.put(collectionName, cached);
            }
        }
        return cached;
    }

    /** 当前 Milvus 配置维度。 */
    public int getDimension() {
        Integer dimension = vectorConfigService.requireMilvusConfig().getDimension();
        return dimension == null ? 0 : dimension.intValue();
    }

    /** 重置缓存（配置变更或测试后调用）。 */
    public void reset() {
        synchronized (modelLock) {
            defaultEmbeddingModel = null;
        }
        synchronized (storeLock) {
            if (defaultMilvusVectorStore != null) {
                try {
                    defaultMilvusVectorStore.close();
                } catch (Exception ignored) {
                    // ignore
                }
            }
            defaultMilvusVectorStore = null;
            for (MilvusVectorStore store : vectorStoreCache.values()) {
                try {
                    store.close();
                } catch (Exception ignored) {
                    // ignore
                }
            }
            vectorStoreCache.clear();
        }
    }

    /** 测试 Milvus 连通性。 */
    public KnowledgeVectorTestVo testMilvusConnection(KnowledgeMilvusConfig config) {
        MilvusVectorStore store = new MilvusVectorStore(config);
        try {
            return store.testConnection();
        } finally {
            store.close();
        }
    }

    /** 测试系统 Embedding 模型连通性。 */
    public KnowledgeVectorTestVo testEmbeddingConnection() {
        try {
            EmbeddingModel model = getDefaultEmbeddingModel();
            List<Float> vector = model.embed("知识库向量化连通性测试");
            return new KnowledgeVectorTestVo(
                    true, "系统 Embedding 模型连接成功，向量大小：" + vector.size(), vector.size());
        } catch (Exception e) {
            LOGGER.warn("系统 Embedding 模型连通性测试失败", e);
            return new KnowledgeVectorTestVo(false, "系统 Embedding 模型连接失败: " + rootMessage(e), null);
        }
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current.getMessage() == null
                ? current.getClass().getSimpleName()
                : current.getMessage();
    }
}
