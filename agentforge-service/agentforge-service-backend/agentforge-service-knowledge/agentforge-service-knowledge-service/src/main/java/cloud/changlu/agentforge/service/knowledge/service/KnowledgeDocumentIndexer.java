package cloud.changlu.agentforge.service.knowledge.service;

import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeMilvusConfig;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeConstants;
import cloud.changlu.agentforge.service.knowledge.support.MarkdownHeaderTextSplitter;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;
import cloud.changlu.agentforge.service.knowledge.vector.MilvusVectorStore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识库文档向量化索引器：Markdown 切分 -> Embedding -> 写入 Milvus。
 *
 * <p>同一文档重新索引前会先按 knowledge_id + document_id 删除旧向量，保证幂等。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Component
public class KnowledgeDocumentIndexer {

    private static final Logger LOGGER = LoggerFactory.getLogger(KnowledgeDocumentIndexer.class);

    private final KnowledgeEmbeddingFactory embeddingFactory;
    private final KnowledgeVectorConfigService vectorConfigService;
    private final MarkdownHeaderTextSplitter splitter = new MarkdownHeaderTextSplitter();

    public KnowledgeDocumentIndexer(
            KnowledgeEmbeddingFactory embeddingFactory,
            KnowledgeVectorConfigService vectorConfigService) {
        this.embeddingFactory = embeddingFactory;
        this.vectorConfigService = vectorConfigService;
    }

    /** 是否为有效的待索引文档。 */
    public boolean isIndexable(KnowledgeDocumentPojo document) {
        return document != null
                && "DOC".equalsIgnoreCase(document.getType())
                && document.getMarkdownContent() != null
                && !document.getMarkdownContent().trim().isEmpty();
    }

    /** 删除某文档的全部向量。 */
    public void removeDocumentVectors(KnowledgeBasePojo knowledgeBase, Long documentId) {
        if (!vectorConfigService.isEnabled()) {
            return;
        }
        if (knowledgeBase == null
                || knowledgeBase.getCollectionName() == null
                || knowledgeBase.getCollectionName().trim().isEmpty()
                || documentId == null) {
            return;
        }
        try {
            MilvusVectorStore store =
                    embeddingFactory.getVectorStore(knowledgeBase.getCollectionName());
            store.deleteByDocuments(
                    knowledgeBase.getCollectionName(),
                    knowledgeBase.getId(),
                    java.util.Collections.singletonList(documentId));
        } catch (Exception e) {
            LOGGER.warn(
                    "删除文档向量失败, knowledgeBaseId={}, documentId={}",
                    knowledgeBase.getId(),
                    documentId,
                    e);
        }
    }

    /**
     * 对文档执行向量化并写入 Milvus。
     *
     * @return 是否写入成功（无正文时直接返回 true）
     */
    public boolean indexDocument(KnowledgeBasePojo knowledgeBase, KnowledgeDocumentPojo document) {
        if (knowledgeBase == null || document == null) {
            return false;
        }
        if (!vectorConfigService.isEnabled()) {
            return true;
        }
        String collectionName = knowledgeBase.getCollectionName();
        if (collectionName == null || collectionName.trim().isEmpty()) {
            throw new IllegalStateException("知识库向量集合未初始化: " + knowledgeBase.getId());
        }
        removeDocumentVectors(knowledgeBase, document.getId());
        if (!isIndexable(document)) {
            return true;
        }
        Map<String, Object> baseMetadata = new LinkedHashMap<String, Object>();
        baseMetadata.put(KnowledgeConstants.META_KNOWLEDGE_ID, knowledgeBase.getId());
        baseMetadata.put(KnowledgeConstants.META_DOCUMENT_ID, document.getId());
        baseMetadata.put(
                KnowledgeConstants.META_VISIT_URL,
                document.getVisitUrl() == null ? "" : document.getVisitUrl());
        baseMetadata.put(
                KnowledgeConstants.META_FILE_NAME,
                document.getName() == null ? "" : document.getName());
        List<MarkdownHeaderTextSplitter.Segment> segments =
                splitter.split(document.getMarkdownContent(), baseMetadata);
        if (segments.isEmpty()) {
            return true;
        }
        EmbeddingModel embeddingModel = embeddingFactory.getDefaultEmbeddingModel();
        List<String> texts = new ArrayList<String>();
        List<List<Float>> vectors = new ArrayList<List<Float>>();
        List<Map<String, Object>> metadatas = new ArrayList<Map<String, Object>>();
        for (MarkdownHeaderTextSplitter.Segment segment : segments) {
            if (segment.getText().trim().isEmpty()) {
                continue;
            }
            texts.add(segment.getText());
            metadatas.add(segment.getMetadata());
        }
        if (texts.isEmpty()) {
            return true;
        }
        List<List<Float>> embedded = embeddingModel.embedAll(texts);
        if (embedded == null || embedded.size() != texts.size()) {
            throw new IllegalStateException("Embedding 模型返回向量数量与分段数量不一致");
        }
        vectors.addAll(embedded);
        KnowledgeMilvusConfig config = vectorConfigService.requireMilvusConfig();
        MilvusVectorStore store = embeddingFactory.getVectorStore(collectionName);
        // 由 Milvus 自动刷新，逐篇强制 flush 会在批量同步时触发限流。
        store.insertBatch(collectionName, config.getDimension(), texts, metadatas, vectors);
        return true;
    }
}
