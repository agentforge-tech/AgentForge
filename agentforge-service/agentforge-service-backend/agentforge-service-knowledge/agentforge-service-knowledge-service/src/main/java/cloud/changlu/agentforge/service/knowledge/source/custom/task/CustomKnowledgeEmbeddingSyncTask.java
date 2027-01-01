package cloud.changlu.agentforge.service.knowledge.source.custom.task;

import cloud.changlu.agentforge.service.knowledge.domain.enums.KnowledgeEnums;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.source.custom.service.CustomKnowledgeDocumentService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定期补偿同步知识库中尚未同步向量的文档。
 *
 * <p>通过 {@code agentforge.knowledge.embedding-sync.enabled} 控制开关，默认关闭以免测试/本地启动时发起远程调用。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Component
@ConditionalOnProperty(
        prefix = "agentforge.knowledge.embedding-sync",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = false)
public class CustomKnowledgeEmbeddingSyncTask {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(CustomKnowledgeEmbeddingSyncTask.class);

    private static final String LOG_PREFIX = "[KNOWLEDGE_EMBEDDING_SYNC]";

    private final CustomKnowledgeDocumentService documentService;
    private final KnowledgeVectorConfigService vectorConfigService;

    public CustomKnowledgeEmbeddingSyncTask(
            CustomKnowledgeDocumentService documentService,
            KnowledgeVectorConfigService vectorConfigService) {
        this.documentService = documentService;
        this.vectorConfigService = vectorConfigService;
    }

    @Scheduled(
            fixedDelayString = "${agentforge.knowledge.embedding-sync.interval-ms:10000}",
            initialDelayString = "${agentforge.knowledge.embedding-sync.initial-delay-ms:10000}")
    public void executeEmbeddingSync() {
        if (!vectorConfigService.isEnabled()) {
            return;
        }
        int batchSize = 20;
        try {
            int customSuccess =
                    documentService.syncUnsyncedDocuments(
                            KnowledgeEnums.SourceType.CUSTOM.getCode(), batchSize);
            int yuqueSuccess =
                    documentService.syncUnsyncedDocuments(
                            KnowledgeEnums.SourceType.YUQUE.getCode(), batchSize);
            if (customSuccess > 0 || yuqueSuccess > 0) {
                LOGGER.info(
                        "{} 本轮向量补偿同步完成, custom={}, yuque={}",
                        LOG_PREFIX,
                        customSuccess,
                        yuqueSuccess);
            }
        } catch (Exception e) {
            LOGGER.warn("{} 向量补偿同步任务异常", LOG_PREFIX, e);
        }
    }
}
