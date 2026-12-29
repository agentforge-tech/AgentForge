package cloud.changlu.agentforge.service.knowledge.service.impl;

import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeDocumentMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueMonitorSyncMapper;
import cloud.changlu.agentforge.service.knowledge.domain.enums.KnowledgeEnums;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeDocumentIndexer;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeDocumentTreeBuilder;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 知识库文档树与批量操作服务。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Service
public class KnowledgeDocumentServiceImpl {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(KnowledgeDocumentServiceImpl.class);

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final KnowledgeDocumentMapper knowledgeDocumentMapper;
    private final KnowledgeYuqueMonitorSyncMapper monitorSyncMapper;
    private final KnowledgeDocumentIndexer documentIndexer;
    private final KnowledgeEmbeddingFactory embeddingFactory;

    public KnowledgeDocumentServiceImpl(
            KnowledgeBaseMapper knowledgeBaseMapper,
            KnowledgeDocumentMapper knowledgeDocumentMapper,
            KnowledgeYuqueMonitorSyncMapper monitorSyncMapper,
            KnowledgeDocumentIndexer documentIndexer,
            KnowledgeEmbeddingFactory embeddingFactory) {
        this.knowledgeBaseMapper = knowledgeBaseMapper;
        this.knowledgeDocumentMapper = knowledgeDocumentMapper;
        this.monitorSyncMapper = monitorSyncMapper;
        this.documentIndexer = documentIndexer;
        this.embeddingFactory = embeddingFactory;
    }

    /** 构建知识库文档树（含同步与监控标识）。 */
    public List<DocumentTreeNodeVo> buildDocumentTree(Long knowledgeBaseId) {
        KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
        query.setKnowledgeBaseId(knowledgeBaseId);
        List<KnowledgeDocumentPojo> documents = knowledgeDocumentMapper.selectList(query);
        Set<String> monitorUuids = new HashSet<String>();
        KnowledgeYuqueMonitorSyncPojo monitorQuery = new KnowledgeYuqueMonitorSyncPojo();
        monitorQuery.setKnowledgeId(knowledgeBaseId);
        List<KnowledgeYuqueMonitorSyncPojo> monitors = monitorSyncMapper.selectList(monitorQuery);
        if (!CollectionUtils.isEmpty(monitors)) {
            for (KnowledgeYuqueMonitorSyncPojo monitor : monitors) {
                if (monitor.getMonitorUuid() != null) {
                    monitorUuids.add(monitor.getMonitorUuid());
                }
            }
        }
        return KnowledgeDocumentTreeBuilder.buildTree(documents, monitorUuids);
    }

    /** 统计知识库文档数（仅 DOC 节点）。 */
    public int countDocuments(Long knowledgeBaseId) {
        if (knowledgeBaseId == null) {
            return 0;
        }
        KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
        query.setKnowledgeBaseId(knowledgeBaseId);
        query.setType(KnowledgeEnums.DocumentType.DOC.getCode());
        List<KnowledgeDocumentPojo> documents = knowledgeDocumentMapper.selectList(query);
        return documents == null ? 0 : documents.size();
    }

    /** 批量查询各知识库文档数。 */
    public java.util.Map<Long, Integer> countDocumentsByKnowledgeBaseIds(
            List<Long> knowledgeBaseIds) {
        java.util.Map<Long, Integer> result = new java.util.HashMap<Long, Integer>();
        if (CollectionUtils.isEmpty(knowledgeBaseIds)) {
            return result;
        }
        for (Long id : knowledgeBaseIds) {
            result.put(id, countDocuments(id));
        }
        return result;
    }

    /** 批量删除文档（同时清理向量）。 */
    @Transactional(rollbackFor = Exception.class)
    public int batchDeleteDocuments(Long knowledgeBaseId, List<Long> documentIds) {
        if (knowledgeBaseId == null || CollectionUtils.isEmpty(documentIds)) {
            return 0;
        }
        KnowledgeBasePojo knowledgeBase = knowledgeBaseMapper.selectById(knowledgeBaseId);
        if (knowledgeBase == null) {
            throw new IllegalArgumentException("知识库不存在: " + knowledgeBaseId);
        }
        if (knowledgeBase.getCollectionName() != null
                && !knowledgeBase.getCollectionName().trim().isEmpty()) {
            try {
                embeddingFactory
                        .getVectorStore(knowledgeBase.getCollectionName())
                        .deleteByDocuments(
                                knowledgeBase.getCollectionName(), knowledgeBaseId, documentIds);
            } catch (Exception e) {
                LOGGER.warn(
                        "批量删除文档向量失败, knowledgeBaseId={}, documentIds={}",
                        knowledgeBaseId,
                        documentIds,
                        e);
            }
        }
        // 文档被删除时同步清理相关监控记录
        List<KnowledgeDocumentPojo> documents = knowledgeDocumentMapper.selectByIds(documentIds);
        if (!CollectionUtils.isEmpty(documents)) {
            Set<String> uuids =
                    documents.stream()
                            .map(KnowledgeDocumentPojo::getUuid)
                            .filter(u -> u != null && !u.isEmpty())
                            .collect(Collectors.toSet());
            for (String uuid : uuids) {
                KnowledgeYuqueMonitorSyncPojo monitor =
                        monitorSyncMapper.selectByKnowledgeIdAndUuid(knowledgeBaseId, uuid);
                if (monitor != null) {
                    monitorSyncMapper.deleteById(monitor.getId());
                }
            }
        }
        return knowledgeDocumentMapper.batchDelete(knowledgeBaseId, documentIds);
    }

    /** 合并多个文档 Markdown。 */
    public String getCombinedMarkdownContent(Long knowledgeBaseId, List<Long> documentIds) {
        if (CollectionUtils.isEmpty(documentIds)) {
            throw new IllegalArgumentException("Document IDs cannot be empty");
        }
        List<KnowledgeDocumentPojo> documents = knowledgeDocumentMapper.selectByIds(documentIds);
        if (CollectionUtils.isEmpty(documents)) {
            throw new IllegalArgumentException("No documents found with the given IDs");
        }
        StringBuilder combined = new StringBuilder();
        for (KnowledgeDocumentPojo doc : documents) {
            if (doc.getKnowledgeBaseId() != null
                    && knowledgeBaseId != null
                    && !knowledgeBaseId.equals(doc.getKnowledgeBaseId())) {
                continue;
            }
            if (doc.getMarkdownContent() != null && !doc.getMarkdownContent().trim().isEmpty()) {
                combined.append("# 标题：").append(doc.getName()).append("\n\n");
                combined.append(doc.getMarkdownContent()).append("\n\n---\n\n");
            }
        }
        return combined.toString();
    }

    /** 获取首个文档内容详情。 */
    public cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeDocumentContentDetailVo
            getDocumentContentDetail(Long knowledgeBaseId, List<Long> documentIds) {
        if (knowledgeBaseId == null) {
            throw new IllegalArgumentException("Knowledge base ID cannot be empty");
        }
        if (CollectionUtils.isEmpty(documentIds)) {
            throw new IllegalArgumentException("Document IDs cannot be empty");
        }
        KnowledgeDocumentPojo document = knowledgeDocumentMapper.selectById(documentIds.get(0));
        if (document == null || !knowledgeBaseId.equals(document.getKnowledgeBaseId())) {
            throw new IllegalArgumentException("No document found with the given ID");
        }
        return new cloud.changlu.agentforge.service.knowledge.domain.vo
                .KnowledgeDocumentContentDetailVo(
                document.getName(),
                document.getMarkdownContent() == null ? "" : document.getMarkdownContent(),
                document.getVisitUrl() == null ? "" : document.getVisitUrl());
    }

    /** 删除知识库全部文档。 */
    public int deleteAllDocuments(Long knowledgeBaseId) {
        KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
        query.setKnowledgeBaseId(knowledgeBaseId);
        List<KnowledgeDocumentPojo> documents = knowledgeDocumentMapper.selectList(query);
        if (CollectionUtils.isEmpty(documents)) {
            return 0;
        }
        List<Long> ids =
                documents.stream().map(KnowledgeDocumentPojo::getId).collect(Collectors.toList());
        return batchDeleteDocuments(knowledgeBaseId, ids);
    }

    /** 按知识库查询全部文档列表。 */
    public List<KnowledgeDocumentPojo> listByKnowledgeBaseId(Long knowledgeBaseId) {
        KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
        query.setKnowledgeBaseId(knowledgeBaseId);
        return knowledgeDocumentMapper.selectList(query);
    }

    /** 只查询文档自身的浅层树节点（不含子节点），供测试或简单展示使用。 */
    public List<DocumentTreeNodeVo> listRootNodes(Long knowledgeBaseId) {
        List<DocumentTreeNodeVo> tree = buildDocumentTree(knowledgeBaseId);
        return tree == null
                ? Collections.<DocumentTreeNodeVo>emptyList()
                : new ArrayList<DocumentTreeNodeVo>(tree);
    }
}
