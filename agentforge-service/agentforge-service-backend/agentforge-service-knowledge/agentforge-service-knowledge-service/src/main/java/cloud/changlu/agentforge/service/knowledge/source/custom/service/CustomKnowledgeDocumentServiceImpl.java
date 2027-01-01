package cloud.changlu.agentforge.service.knowledge.source.custom.service;

import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeDocumentMapper;
import cloud.changlu.agentforge.service.knowledge.domain.enums.KnowledgeEnums;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentAddDirReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentAddDocReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentDeleteReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentMoveReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentUpdateReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentDetailVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentSearchVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeDocumentIndexer;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeDocumentServiceImpl;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeConstants;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeIdGenerator;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeSearchScorer;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;
import cloud.changlu.agentforge.service.knowledge.vector.MilvusVectorStore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 自定义知识库文档服务：目录/文档 CRUD、拖拽移动、关键词+语义混合搜索、向量同步。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Service
public class CustomKnowledgeDocumentServiceImpl implements CustomKnowledgeDocumentService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(CustomKnowledgeDocumentServiceImpl.class);

    private static final Object[] EMBEDDING_SYNC_LOCKS = new Object[64];

    static {
        for (int i = 0; i < EMBEDDING_SYNC_LOCKS.length; i++) {
            EMBEDDING_SYNC_LOCKS[i] = new Object();
        }
    }

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final KnowledgeDocumentMapper knowledgeDocumentMapper;
    private final KnowledgeDocumentServiceImpl knowledgeDocumentService;
    private final KnowledgeDocumentIndexer documentIndexer;
    private final KnowledgeEmbeddingFactory embeddingFactory;
    private final cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService
            vectorConfigService;

    public CustomKnowledgeDocumentServiceImpl(
            KnowledgeBaseMapper knowledgeBaseMapper,
            KnowledgeDocumentMapper knowledgeDocumentMapper,
            KnowledgeDocumentServiceImpl knowledgeDocumentService,
            KnowledgeDocumentIndexer documentIndexer,
            KnowledgeEmbeddingFactory embeddingFactory,
            cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService
                    vectorConfigService) {
        this.knowledgeBaseMapper = knowledgeBaseMapper;
        this.knowledgeDocumentMapper = knowledgeDocumentMapper;
        this.knowledgeDocumentService = knowledgeDocumentService;
        this.documentIndexer = documentIndexer;
        this.embeddingFactory = embeddingFactory;
        this.vectorConfigService = vectorConfigService;
    }

    /** 文档树（按最新排序）。 */
    public List<DocumentTreeNodeVo> getDocumentTree(Long knowledgeBaseId) {
        ensureCustomKnowledgeBase(knowledgeBaseId);
        return knowledgeDocumentService.buildDocumentTree(knowledgeBaseId);
    }

    @Override
    public Long requireDocumentId(Long knowledgeBaseId, String documentUuid) {
        ensureCustomKnowledgeBase(knowledgeBaseId);
        if (!StringUtils.hasText(documentUuid)) {
            throw new IllegalArgumentException("文档 UUID 不能为空");
        }
        KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
        query.setKnowledgeBaseId(knowledgeBaseId);
        query.setUuid(documentUuid);
        query.setType(KnowledgeEnums.DocumentType.DOC.getCode());
        query.setSourceType(KnowledgeEnums.SourceType.CUSTOM.getCode());
        for (KnowledgeDocumentPojo doc : knowledgeDocumentMapper.selectList(query)) {
            if (documentUuid.equals(doc.getUuid())
                    && isSearchableCustomDocument(doc, knowledgeBaseId)) {
                return doc.getId();
            }
        }
        throw new IllegalArgumentException("文档不存在");
    }

    /** 新增目录。 */
    @Transactional(rollbackFor = Exception.class)
    public CustomKnowledgeDocumentDetailVo addDirectory(CustomKnowledgeDocumentAddDirReq request) {
        validateTitle(request == null ? null : request.getTitle());
        KnowledgeBasePojo knowledgeBase = ensureCustomKnowledgeBase(request.getKnowledgeBaseId());
        validateParentIfPresent(knowledgeBase.getId(), request.getParentUuid());
        KnowledgeDocumentPojo documentPojo =
                buildBaseNode(
                        knowledgeBase.getId(),
                        request.getTitle(),
                        request.getParentUuid(),
                        KnowledgeEnums.DocumentType.DIR.getCode());
        knowledgeDocumentMapper.insert(documentPojo);
        touchKnowledgeBaseModifyTime(knowledgeBase.getId());
        return CustomKnowledgeDocumentDetailVo.from(
                knowledgeDocumentMapper.selectById(documentPojo.getId()));
    }

    /** 新增文档。 */
    @Transactional(rollbackFor = Exception.class)
    public CustomKnowledgeDocumentDetailVo addDocument(CustomKnowledgeDocumentAddDocReq request) {
        validateTitle(request == null ? null : request.getTitle());
        KnowledgeBasePojo knowledgeBase = ensureCustomKnowledgeBase(request.getKnowledgeBaseId());
        validateParentIfPresent(knowledgeBase.getId(), request.getParentUuid());
        KnowledgeDocumentPojo documentPojo =
                buildBaseNode(
                        knowledgeBase.getId(),
                        request.getTitle(),
                        request.getParentUuid(),
                        KnowledgeEnums.DocumentType.DOC.getCode());
        documentPojo.setMarkdownContent(defaultContent(request.getContent()));
        documentPojo.setOriginContent(defaultContent(request.getOriginContent()));
        documentPojo.setVisitUrl(buildDocumentVisitUrl(knowledgeBase, documentPojo));
        documentPojo.setContentUpdatedAt(new Date());
        knowledgeDocumentMapper.insert(documentPojo);
        touchKnowledgeBaseModifyTime(knowledgeBase.getId());
        return CustomKnowledgeDocumentDetailVo.from(
                knowledgeDocumentMapper.selectById(documentPojo.getId()));
    }

    /** 更新文档。 */
    @Transactional(rollbackFor = Exception.class)
    public CustomKnowledgeDocumentDetailVo updateDocument(
            CustomKnowledgeDocumentUpdateReq request) {
        validateTitle(request == null ? null : request.getTitle());
        KnowledgeBasePojo knowledgeBase = ensureCustomKnowledgeBase(request.getKnowledgeBaseId());
        KnowledgeDocumentPojo existing =
                getCustomDocument(knowledgeBase.getId(), request.getDocumentId());
        if (StringUtils.hasText(request.getParentUuid())) {
            validateParentIfPresent(knowledgeBase.getId(), request.getParentUuid());
            validateNoCycle(knowledgeBase.getId(), existing.getUuid(), request.getParentUuid());
            existing.setParentUuid(request.getParentUuid());
        }
        existing.setName(request.getTitle());
        if (KnowledgeEnums.DocumentType.DOC.getCode().equalsIgnoreCase(existing.getType())) {
            existing.setMarkdownContent(
                    request.getContent() == null
                            ? existing.getMarkdownContent()
                            : request.getContent());
            existing.setOriginContent(
                    request.getOriginContent() == null
                            ? existing.getOriginContent()
                            : request.getOriginContent());
            existing.setVisitUrl(buildDocumentVisitUrl(knowledgeBase, existing));
            existing.setContentUpdatedAt(new Date());
            existing.setIsSyncEmbedding(KnowledgeEnums.EmbeddingSyncStatus.UNSYNCED.getCode());
        }
        knowledgeDocumentMapper.update(existing);
        touchKnowledgeBaseModifyTime(knowledgeBase.getId());
        // 同步更新向量（失败不影响主流程）
        if (vectorConfigService.isEnabled()) {
            try {
                syncCustomDocumentEmbedding(existing.getId());
            } catch (Exception e) {
                LOGGER.warn("更新文档后同步向量失败: documentId={}", existing.getId(), e);
            }
        }
        return CustomKnowledgeDocumentDetailVo.from(
                knowledgeDocumentMapper.selectById(existing.getId()));
    }

    /** 拖拽移动节点。 */
    @Transactional(rollbackFor = Exception.class)
    public CustomKnowledgeDocumentDetailVo moveDocument(CustomKnowledgeDocumentMoveReq request) {
        KnowledgeBasePojo knowledgeBase = ensureCustomKnowledgeBase(request.getKnowledgeBaseId());
        List<KnowledgeDocumentPojo> allDocuments = listKnowledgeDocuments(knowledgeBase.getId());
        KnowledgeDocumentPojo source =
                findDocumentByUuid(allDocuments, request.getSourceUuid(), "源节点不存在");
        KnowledgeDocumentPojo target =
                findDocumentByUuid(allDocuments, request.getTargetUuid(), "目标节点不存在");
        if (source.getId().equals(target.getId())) {
            throw new IllegalArgumentException("不能拖拽到当前节点自身");
        }
        String dropType =
                request.getDropType() == null ? "inner" : request.getDropType().toLowerCase();
        if (!"before".equals(dropType) && !"after".equals(dropType) && !"inner".equals(dropType)) {
            throw new IllegalArgumentException("不支持的拖拽位置: " + request.getDropType());
        }
        String oldParentUuid = source.getParentUuid();
        String targetParentUuid =
                "inner".equals(dropType) ? target.getUuid() : target.getParentUuid();
        validateNoCycle(knowledgeBase.getId(), source.getUuid(), targetParentUuid);

        List<KnowledgeDocumentPojo> destinationSiblings =
                allDocuments.stream()
                        .filter(document -> !source.getId().equals(document.getId()))
                        .filter(
                                document ->
                                        equalsNullable(targetParentUuid, document.getParentUuid()))
                        .sorted(documentPositionComparator())
                        .collect(java.util.stream.Collectors.toList());

        int insertIndex = destinationSiblings.size();
        if (!"inner".equals(dropType)) {
            int targetIndex = -1;
            for (int index = 0; index < destinationSiblings.size(); index++) {
                if (target.getId().equals(destinationSiblings.get(index).getId())) {
                    targetIndex = index;
                    break;
                }
            }
            if (targetIndex < 0) {
                throw new IllegalArgumentException("目标节点位置无效");
            }
            insertIndex = "before".equals(dropType) ? targetIndex : targetIndex + 1;
        }
        source.setParentUuid(targetParentUuid);
        destinationSiblings.add(insertIndex, source);
        updateSiblingPositions(knowledgeBase.getId(), targetParentUuid, destinationSiblings);

        if (!equalsNullable(oldParentUuid, targetParentUuid)) {
            List<KnowledgeDocumentPojo> oldSiblings =
                    allDocuments.stream()
                            .filter(document -> !source.getId().equals(document.getId()))
                            .filter(
                                    document ->
                                            equalsNullable(oldParentUuid, document.getParentUuid()))
                            .sorted(documentPositionComparator())
                            .collect(java.util.stream.Collectors.toList());
            updateSiblingPositions(knowledgeBase.getId(), oldParentUuid, oldSiblings);
        }
        return CustomKnowledgeDocumentDetailVo.from(
                knowledgeDocumentMapper.selectById(source.getId()));
    }

    /** 文档详情。 */
    public CustomKnowledgeDocumentDetailVo getDocumentDetail(
            Long knowledgeBaseId, Long documentId) {
        ensureCustomKnowledgeBase(knowledgeBaseId);
        return CustomKnowledgeDocumentDetailVo.from(getCustomDocument(knowledgeBaseId, documentId));
    }

    /** 混合搜索自定义知识库文档。 */
    public List<CustomKnowledgeDocumentSearchVo> searchDocuments(
            Long knowledgeBaseId, String keyword, Integer limit) {
        KnowledgeBasePojo knowledgeBase = ensureCustomKnowledgeBase(knowledgeBaseId);
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (normalizedKeyword.isEmpty()) {
            return new ArrayList<CustomKnowledgeDocumentSearchVo>();
        }
        int resultLimit =
                limit == null
                        ? KnowledgeConstants.DEFAULT_SEARCH_LIMIT
                        : Math.max(1, Math.min(limit, KnowledgeConstants.MAX_SEARCH_LIMIT));
        Map<Long, SearchCandidate> candidates = new HashMap<Long, SearchCandidate>();
        addKeywordCandidates(candidates, knowledgeBaseId, normalizedKeyword);
        addSemanticCandidates(candidates, knowledgeBase, normalizedKeyword);
        List<SearchCandidate> ordered = new ArrayList<SearchCandidate>();
        for (SearchCandidate candidate : candidates.values()) {
            if (isSearchableCustomDocument(candidate.document, knowledgeBaseId)) {
                ordered.add(candidate);
            }
        }
        ordered.sort(
                Comparator.comparingDouble(SearchCandidate::relevanceScore)
                        .reversed()
                        .thenComparing(
                                (SearchCandidate c) -> c.keywordScore, Comparator.reverseOrder())
                        .thenComparing(
                                (SearchCandidate c) -> c.semanticScore, Comparator.reverseOrder()));
        List<CustomKnowledgeDocumentSearchVo> result =
                new ArrayList<CustomKnowledgeDocumentSearchVo>();
        for (int i = 0; i < ordered.size() && i < resultLimit; i++) {
            result.add(toSearchVo(ordered.get(i), normalizedKeyword));
        }
        return result;
    }

    private void addKeywordCandidates(
            Map<Long, SearchCandidate> candidates, Long knowledgeBaseId, String keyword) {
        List<KnowledgeDocumentPojo> documents =
                knowledgeDocumentMapper.searchByKeyword(keyword, knowledgeBaseId);
        if (CollectionUtils.isEmpty(documents)) {
            return;
        }
        for (KnowledgeDocumentPojo document : documents) {
            if (!isSearchableCustomDocument(document, knowledgeBaseId)) {
                continue;
            }
            SearchCandidate candidate = candidates.get(document.getId());
            if (candidate == null) {
                candidate = new SearchCandidate(document);
                candidates.put(document.getId(), candidate);
            }
            double score =
                    KnowledgeSearchScorer.keywordScore(
                            document.getName(), document.getMarkdownContent(), keyword);
            if (score > candidate.keywordScore) {
                candidate.keywordScore = score;
            }
        }
    }

    private void addSemanticCandidates(
            Map<Long, SearchCandidate> candidates,
            KnowledgeBasePojo knowledgeBase,
            String keyword) {
        if (!vectorConfigService.isEnabled()) {
            return;
        }
        if (!StringUtils.hasText(knowledgeBase.getCollectionName())) {
            return;
        }
        try {
            List<Float> queryVector = embeddingFactory.getDefaultEmbeddingModel().embed(keyword);
            MilvusVectorStore store =
                    embeddingFactory.getVectorStore(knowledgeBase.getCollectionName());
            List<MilvusVectorStore.VectorSearchMatch> matches =
                    store.search(
                            knowledgeBase.getCollectionName(),
                            embeddingFactory.getDimension(),
                            queryVector,
                            KnowledgeConstants.VECTOR_CANDIDATE_LIMIT,
                            KnowledgeConstants.VECTOR_MIN_SCORE);
            Map<Long, Double> semanticScores = new HashMap<Long, Double>();
            Map<Long, String> snippets = new HashMap<Long, String>();
            List<Long> missingIds = new ArrayList<Long>();
            for (MilvusVectorStore.VectorSearchMatch match : matches) {
                Object docIdValue = match.getMetadata().get(KnowledgeConstants.META_DOCUMENT_ID);
                if (docIdValue == null) {
                    continue;
                }
                Long documentId = Long.valueOf(String.valueOf(docIdValue));
                Double current = semanticScores.get(documentId);
                if (current == null || match.getScore() > current.doubleValue()) {
                    semanticScores.put(documentId, Double.valueOf(match.getScore()));
                    snippets.put(documentId, match.getText());
                }
                if (!candidates.containsKey(documentId)) {
                    missingIds.add(documentId);
                }
            }
            if (!missingIds.isEmpty()) {
                List<KnowledgeDocumentPojo> semanticDocuments =
                        knowledgeDocumentMapper.selectByIds(missingIds);
                if (!CollectionUtils.isEmpty(semanticDocuments)) {
                    for (KnowledgeDocumentPojo document : semanticDocuments) {
                        if (isSearchableCustomDocument(document, knowledgeBase.getId())) {
                            candidates.put(document.getId(), new SearchCandidate(document));
                        }
                    }
                }
            }
            for (Map.Entry<Long, String> entry : snippets.entrySet()) {
                SearchCandidate candidate = candidates.get(entry.getKey());
                if (candidate != null) {
                    Double score = semanticScores.get(entry.getKey());
                    candidate.semanticScore =
                            Math.max(
                                    candidate.semanticScore,
                                    score == null ? 0D : score.doubleValue());
                    candidate.semanticSnippet = entry.getValue();
                }
            }
        } catch (Exception e) {
            LOGGER.warn("自定义知识库语义检索失败，已降级为关键词检索, knowledgeBaseId={}", knowledgeBase.getId(), e);
        }
    }

    private boolean isSearchableCustomDocument(
            KnowledgeDocumentPojo document, Long knowledgeBaseId) {
        return document != null
                && knowledgeBaseId.equals(document.getKnowledgeBaseId())
                && KnowledgeEnums.SourceType.CUSTOM
                        .getCode()
                        .equalsIgnoreCase(document.getSourceType())
                && KnowledgeEnums.DocumentType.DOC.getCode().equalsIgnoreCase(document.getType());
    }

    private CustomKnowledgeDocumentSearchVo toSearchVo(SearchCandidate candidate, String keyword) {
        KnowledgeDocumentPojo document = candidate.document;
        String snippet =
                StringUtils.hasText(candidate.semanticSnippet)
                        ? candidate.semanticSnippet
                        : KnowledgeSearchScorer.buildSnippet(
                                document.getMarkdownContent(), keyword, 160);
        CustomKnowledgeDocumentSearchVo vo = new CustomKnowledgeDocumentSearchVo();
        vo.setDocumentId(document.getId());
        vo.setUuid(document.getUuid());
        vo.setParentUuid(document.getParentUuid());
        vo.setTitle(document.getName());
        vo.setSnippet(snippet);
        vo.setContentUpdatedAt(documentUpdatedAt(document));
        return vo;
    }

    private Date documentUpdatedAt(KnowledgeDocumentPojo document) {
        if (document.getContentUpdatedAt() != null) {
            return document.getContentUpdatedAt();
        }
        if (document.getPublishedAt() != null) {
            return document.getPublishedAt();
        }
        return document.getCreatedAt();
    }

    /** 删除文档（同时清理向量）。 */
    @Transactional(rollbackFor = Exception.class)
    public int deleteDocument(CustomKnowledgeDocumentDeleteReq request) {
        if (request == null
                || request.getKnowledgeBaseId() == null
                || request.getDocumentId() == null) {
            throw new IllegalArgumentException("knowledgeBaseId 与 documentId 不能为空");
        }
        ensureCustomKnowledgeBase(request.getKnowledgeBaseId());
        List<Long> deleteIds = new ArrayList<Long>();
        collectSubtreeIds(request.getKnowledgeBaseId(), request.getDocumentId(), deleteIds);
        return knowledgeDocumentService.batchDeleteDocuments(
                request.getKnowledgeBaseId(), deleteIds);
    }

    private void collectSubtreeIds(Long knowledgeBaseId, Long documentId, List<Long> collect) {
        if (collect.contains(documentId)) {
            return;
        }
        KnowledgeDocumentPojo document = knowledgeDocumentMapper.selectById(documentId);
        if (document == null) {
            return;
        }
        collect.add(documentId);
        List<KnowledgeDocumentPojo> all = listKnowledgeDocuments(knowledgeBaseId);
        for (KnowledgeDocumentPojo doc : all) {
            if (document.getUuid() != null
                    && document.getUuid().equals(doc.getParentUuid())
                    && !collect.contains(doc.getId())) {
                collectSubtreeIds(knowledgeBaseId, doc.getId(), collect);
            }
        }
    }

    /** 同步单篇自定义文档的向量。 */
    public boolean syncCustomDocumentEmbedding(Long documentId) {
        if (documentId == null) {
            throw new IllegalArgumentException("documentId不能为空");
        }
        if (!vectorConfigService.isEnabled()) {
            LOGGER.debug("知识库向量化未开启，跳过文档向量同步, documentId={}", documentId);
            return true;
        }
        Object lock =
                EMBEDDING_SYNC_LOCKS[
                        Math.floorMod(documentId.hashCode(), EMBEDDING_SYNC_LOCKS.length)];
        synchronized (lock) {
            KnowledgeDocumentPojo document = knowledgeDocumentMapper.selectById(documentId);
            if (document == null) {
                return false;
            }
            if (!KnowledgeEnums.SourceType.CUSTOM
                            .getCode()
                            .equalsIgnoreCase(document.getSourceType())
                    || !KnowledgeEnums.DocumentType.DOC
                            .getCode()
                            .equalsIgnoreCase(document.getType())) {
                return false;
            }
            if (KnowledgeEnums.EmbeddingSyncStatus.SYNCED
                    .getCode()
                    .equals(document.getIsSyncEmbedding())) {
                return true;
            }
            KnowledgeBasePojo knowledgeBase =
                    ensureCustomKnowledgeBase(document.getKnowledgeBaseId());
            try {
                documentIndexer.indexDocument(knowledgeBase, document);
                int updated =
                        knowledgeDocumentMapper.markEmbeddingSynced(
                                document.getId(),
                                document.getName(),
                                document.getMarkdownContent(),
                                document.getVisitUrl());
                if (updated == 0) {
                    return false;
                }
                return true;
            } catch (Exception e) {
                LOGGER.warn(
                        "自定义知识库文档向量同步失败, knowledgeBaseId={}, documentId={}",
                        knowledgeBase.getId(),
                        documentId,
                        e);
                knowledgeDocumentMapper.updateSyncEmbeddingStatus(documentId, 0);
                return false;
            }
        }
    }

    /** 批量补偿同步未同步文档。 */
    public int syncUnsyncedDocuments(String sourceType, int limit) {
        List<KnowledgeDocumentPojo> documents =
                knowledgeDocumentMapper.selectUnsyncedDocumentsBySourceType(sourceType, limit);
        if (CollectionUtils.isEmpty(documents)) {
            return 0;
        }
        int success = 0;
        for (KnowledgeDocumentPojo document : documents) {
            try {
                if (KnowledgeEnums.SourceType.CUSTOM.getCode().equalsIgnoreCase(sourceType)) {
                    if (syncCustomDocumentEmbedding(document.getId())) {
                        success++;
                    }
                } else {
                    KnowledgeBasePojo knowledgeBase =
                            knowledgeBaseMapper.selectById(document.getKnowledgeBaseId());
                    if (knowledgeBase != null) {
                        documentIndexer.indexDocument(knowledgeBase, document);
                        knowledgeDocumentMapper.markEmbeddingSynced(
                                document.getId(),
                                document.getName(),
                                document.getMarkdownContent(),
                                document.getVisitUrl());
                        success++;
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("补偿同步文档向量失败, documentId={}", document.getId(), e);
            }
        }
        return success;
    }

    private KnowledgeBasePojo ensureCustomKnowledgeBase(Long knowledgeBaseId) {
        if (knowledgeBaseId == null) {
            throw new IllegalArgumentException("knowledgeBaseId不能为空");
        }
        KnowledgeBasePojo knowledgeBase = knowledgeBaseMapper.selectById(knowledgeBaseId);
        if (knowledgeBase == null) {
            throw new IllegalArgumentException("知识库不存在: " + knowledgeBaseId);
        }
        if (!KnowledgeEnums.KnowledgeBaseType.CUSTOM
                .getCode()
                .equalsIgnoreCase(knowledgeBase.getType())) {
            throw new IllegalArgumentException("当前知识库不是自定义知识库: " + knowledgeBaseId);
        }
        return knowledgeBase;
    }

    private KnowledgeDocumentPojo buildBaseNode(
            Long knowledgeBaseId, String title, String parentUuid, String type) {
        Date now = new Date();
        KnowledgeDocumentPojo documentPojo = new KnowledgeDocumentPojo();
        documentPojo.setKnowledgeBaseId(knowledgeBaseId);
        documentPojo.setName(title);
        documentPojo.setUuid(KnowledgeIdGenerator.nextUuid());
        documentPojo.setParentUuid(StringUtils.hasText(parentUuid) ? parentUuid : null);
        documentPojo.setSortOrder(nextSiblingSortOrder(knowledgeBaseId, parentUuid));
        documentPojo.setType(type);
        documentPojo.setCreatedAt(now);
        documentPojo.setContentUpdatedAt(now);
        documentPojo.setPublishedAt(now);
        documentPojo.setFirstPublishedAt(now);
        documentPojo.setSourceType(KnowledgeEnums.SourceType.CUSTOM.getCode());
        documentPojo.setIsSyncEmbedding(KnowledgeEnums.EmbeddingSyncStatus.UNSYNCED.getCode());
        documentPojo.setVisitUrl("");
        documentPojo.setBookId("");
        return documentPojo;
    }

    private void validateTitle(String title) {
        if (!StringUtils.hasText(title)) {
            throw new IllegalArgumentException("标题不能为空");
        }
    }

    private void validateParentIfPresent(Long knowledgeBaseId, String parentUuid) {
        if (!StringUtils.hasText(parentUuid)) {
            return;
        }
        KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
        query.setKnowledgeBaseId(knowledgeBaseId);
        query.setUuid(parentUuid);
        List<KnowledgeDocumentPojo> documents = knowledgeDocumentMapper.selectList(query);
        if (CollectionUtils.isEmpty(documents)) {
            throw new IllegalArgumentException("父节点不存在: " + parentUuid);
        }
    }

    private void validateNoCycle(
            Long knowledgeBaseId, String currentUuid, String targetParentUuid) {
        if (!StringUtils.hasText(targetParentUuid) || currentUuid.equals(targetParentUuid)) {
            if (currentUuid.equals(targetParentUuid)) {
                throw new IllegalArgumentException("父目录不能是当前节点本身");
            }
            return;
        }
        List<KnowledgeDocumentPojo> allDocuments = listKnowledgeDocuments(knowledgeBaseId);
        List<String> subtreeUuids = new ArrayList<String>();
        collectSubtreeUuids(currentUuid, allDocuments, subtreeUuids);
        if (subtreeUuids.contains(targetParentUuid)) {
            throw new IllegalArgumentException("父目录不能挂载到自己的子节点下");
        }
    }

    private void collectSubtreeUuids(
            String rootUuid, List<KnowledgeDocumentPojo> allDocuments, List<String> result) {
        if (result.contains(rootUuid)) {
            return;
        }
        result.add(rootUuid);
        for (KnowledgeDocumentPojo doc : allDocuments) {
            if (rootUuid.equals(doc.getParentUuid())) {
                collectSubtreeUuids(doc.getUuid(), allDocuments, result);
            }
        }
    }

    private KnowledgeDocumentPojo findDocumentByUuid(
            List<KnowledgeDocumentPojo> documents, String uuid, String errorMessage) {
        for (KnowledgeDocumentPojo document : documents) {
            if (uuid != null && uuid.equals(document.getUuid())) {
                return document;
            }
        }
        throw new IllegalArgumentException(errorMessage + ": " + uuid);
    }

    private int nextSiblingSortOrder(Long knowledgeBaseId, String parentUuid) {
        int max = -1;
        for (KnowledgeDocumentPojo document : listKnowledgeDocuments(knowledgeBaseId)) {
            if (equalsNullable(parentUuid, document.getParentUuid())
                    && document.getSortOrder() != null
                    && document.getSortOrder().intValue() > max) {
                max = document.getSortOrder().intValue();
            }
        }
        return max + 1;
    }

    private Comparator<KnowledgeDocumentPojo> documentPositionComparator() {
        return Comparator.comparing(
                        KnowledgeDocumentPojo::getSortOrder,
                        Comparator.nullsLast(Integer::compareTo))
                .thenComparing(
                        KnowledgeDocumentPojo::getId,
                        Comparator.nullsLast(Comparator.reverseOrder()));
    }

    private void updateSiblingPositions(
            Long knowledgeBaseId, String parentUuid, List<KnowledgeDocumentPojo> siblings) {
        for (int index = 0; index < siblings.size(); index++) {
            KnowledgeDocumentPojo sibling = siblings.get(index);
            sibling.setParentUuid(parentUuid);
            sibling.setSortOrder(Integer.valueOf(index));
            knowledgeDocumentMapper.updatePosition(
                    sibling.getId(), knowledgeBaseId, parentUuid, Integer.valueOf(index));
        }
    }

    private KnowledgeDocumentPojo getCustomDocument(Long knowledgeBaseId, Long documentId) {
        KnowledgeDocumentPojo document = knowledgeDocumentMapper.selectById(documentId);
        if (document == null || !knowledgeBaseId.equals(document.getKnowledgeBaseId())) {
            throw new IllegalArgumentException("文档不存在: " + documentId);
        }
        if (!KnowledgeEnums.SourceType.CUSTOM
                .getCode()
                .equalsIgnoreCase(document.getSourceType())) {
            throw new IllegalArgumentException("当前文档不是自定义知识库文档: " + documentId);
        }
        return document;
    }

    private List<KnowledgeDocumentPojo> listKnowledgeDocuments(Long knowledgeBaseId) {
        KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
        query.setKnowledgeBaseId(knowledgeBaseId);
        return knowledgeDocumentMapper.selectList(query);
    }

    private String buildDocumentVisitUrl(
            KnowledgeBasePojo knowledgeBase, KnowledgeDocumentPojo document) {
        if (!StringUtils.hasText(knowledgeBase.getSlug())) {
            throw new IllegalArgumentException("知识库 slug 不能为空，无法生成文档访问地址");
        }
        if (!StringUtils.hasText(document.getUuid())) {
            throw new IllegalArgumentException("文档 uuid 不能为空，无法生成文档访问地址");
        }
        return "/knowledge/" + knowledgeBase.getSlug() + "/" + document.getUuid();
    }

    private String defaultContent(String content) {
        return content == null ? "" : content;
    }

    private static boolean equalsNullable(String left, String right) {
        return left == null ? right == null : left.equals(right);
    }

    private void touchKnowledgeBaseModifyTime(Long knowledgeBaseId) {
        if (knowledgeBaseId == null) {
            return;
        }
        KnowledgeBasePojo knowledgeBase = knowledgeBaseMapper.selectById(knowledgeBaseId);
        if (knowledgeBase != null) {
            knowledgeBase.setModifyTime(new Date());
            knowledgeBaseMapper.update(knowledgeBase);
        }
    }

    private static class SearchCandidate {
        private final KnowledgeDocumentPojo document;
        private String semanticSnippet;
        private double keywordScore;
        private double semanticScore;

        private SearchCandidate(KnowledgeDocumentPojo document) {
            this.document = document;
        }

        private double relevanceScore() {
            return KnowledgeSearchScorer.weightedScore(
                    keywordScore,
                    semanticScore,
                    KnowledgeConstants.DEFAULT_KEYWORD_WEIGHT,
                    KnowledgeConstants.DEFAULT_SEMANTIC_WEIGHT);
        }
    }
}
