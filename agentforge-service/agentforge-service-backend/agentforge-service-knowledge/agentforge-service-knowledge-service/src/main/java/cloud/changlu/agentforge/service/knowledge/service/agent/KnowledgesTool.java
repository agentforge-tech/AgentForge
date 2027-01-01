package cloud.changlu.agentforge.service.knowledge.service.agent;

import cloud.changlu.agentforge.model.tool.P;
import cloud.changlu.agentforge.model.tool.Tool;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeDocumentMapper;
import cloud.changlu.agentforge.service.knowledge.domain.enums.KnowledgeEnums;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.service.agent.vo.DocumentDetailVo;
import cloud.changlu.agentforge.service.knowledge.service.agent.vo.KnowledgeDirectoryVo;
import cloud.changlu.agentforge.service.knowledge.service.agent.vo.KnowledgeSearchVo;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeConstants;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;
import cloud.changlu.agentforge.service.knowledge.vector.MilvusVectorStore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Agent 知识库检索工具：支持多知识库搜索、文档详情、目录浏览与访问链接查询。
 *
 * <p>与参考实现保持一致，Agent 通过工具按需调用来检索知识库，而不是无条件做 RAG 注入。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgesTool {

    private static final Logger LOGGER = LoggerFactory.getLogger(KnowledgesTool.class);

    private static final int MAX_HITS = 20;
    private static final int DOCUMENT_CONTENT_LIMIT = 100_000_000;

    private final Map<Long, KnowledgeBasePojo> knowledgeBases =
            new LinkedHashMap<Long, KnowledgeBasePojo>();
    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final KnowledgeDocumentMapper knowledgeDocumentMapper;
    private final KnowledgeVectorConfigService vectorConfigService;
    private final KnowledgeEmbeddingFactory embeddingFactory;

    public KnowledgesTool(
            List<Long> knowledgeIds,
            KnowledgeBaseMapper knowledgeBaseMapper,
            KnowledgeDocumentMapper knowledgeDocumentMapper,
            KnowledgeVectorConfigService vectorConfigService,
            KnowledgeEmbeddingFactory embeddingFactory) {
        this.knowledgeBaseMapper = knowledgeBaseMapper;
        this.knowledgeDocumentMapper = knowledgeDocumentMapper;
        this.vectorConfigService = vectorConfigService;
        this.embeddingFactory = embeddingFactory;
        if (CollectionUtils.isEmpty(knowledgeIds)) {
            return;
        }
        for (Long knowledgeId : knowledgeIds) {
            if (knowledgeId == null || knowledgeBases.containsKey(knowledgeId)) {
                continue;
            }
            try {
                KnowledgeBasePojo pojo = knowledgeBaseMapper.selectById(knowledgeId);
                if (pojo != null) {
                    knowledgeBases.put(knowledgeId, pojo);
                }
            } catch (Exception e) {
                LOGGER.warn("加载知识库信息失败: knowledgeId={}", knowledgeId, e);
            }
        }
    }

    /** 可用知识库列表。 */
    public Map<Long, String> getAvailableKnowledgeBases() {
        Map<Long, String> result = new LinkedHashMap<Long, String>();
        for (Map.Entry<Long, KnowledgeBasePojo> entry : knowledgeBases.entrySet()) {
            result.put(entry.getKey(), entry.getValue().getName());
        }
        return Collections.unmodifiableMap(result);
    }

    private KnowledgeBasePojo requireKnowledgeBase(Long knowledgeId) {
        if (knowledgeId == null) {
            throw new IllegalArgumentException("knowledgeId 不能为空");
        }
        KnowledgeBasePojo pojo = knowledgeBases.get(knowledgeId);
        if (pojo == null) {
            String available =
                    knowledgeBases.entrySet().stream()
                            .map(entry -> entry.getKey() + "(" + entry.getValue().getName() + ")")
                            .reduce((a, b) -> a + ", " + b)
                            .orElse("无");
            throw new IllegalArgumentException(
                    String.format("知识库 ID=%d 不存在。可用的知识库: %s", knowledgeId, available));
        }
        return pojo;
    }

    @Tool(
            name = "searchKnowledgeDocuments",
            value =
                    "搜索指定知识库的文档，支持按名称、关键词查询，返回文档基本信息（含UUID、标题、摘要）。"
                            + "使用前需通过可用知识库列表确认 knowledgeId。")
    public KnowledgeSearchVo searchKnowledgeDocuments(
            @P(value = "知识库ID，必须从可用知识库中选择", required = true) Long knowledgeId,
            @P(value = "搜索关键词，需包含文档名称或核心内容描述", required = true) String question) {
        long start = System.nanoTime();
        KnowledgeSearchVo result = new KnowledgeSearchVo();
        result.setQuestion(question);
        if (!StringUtils.hasText(question)) {
            return result;
        }
        try {
            KnowledgeBasePojo knowledgeBase = requireKnowledgeBase(knowledgeId);
            List<KnowledgeSearchVo.DocumentHit> hits =
                    new ArrayList<KnowledgeSearchVo.DocumentHit>();
            Set<Long> vectorMatchedDocIds = new HashSet<Long>();
            List<MilvusVectorStore.VectorSearchMatch> vectorMatches =
                    searchVectors(knowledgeBase, question);
            for (MilvusVectorStore.VectorSearchMatch match : vectorMatches) {
                Object docIdValue = match.getMetadata().get(KnowledgeConstants.META_DOCUMENT_ID);
                if (docIdValue != null) {
                    vectorMatchedDocIds.add(Long.valueOf(String.valueOf(docIdValue)));
                }
            }
            for (Long docId : vectorMatchedDocIds) {
                if (hits.size() >= MAX_HITS) {
                    break;
                }
                KnowledgeDocumentPojo document = knowledgeDocumentMapper.selectById(docId);
                if (document != null
                        && knowledgeId.equals(document.getKnowledgeBaseId())
                        && isDoc(document)) {
                    KnowledgeSearchVo.DocumentHit hit = convertToDocumentHit(document);
                    hit.setRelationParagraphs(buildRelationParagraphs(docId, vectorMatches));
                    hits.add(hit);
                }
            }
            List<KnowledgeDocumentPojo> keywordDocuments =
                    knowledgeDocumentMapper.searchByKeyword(question, knowledgeId);
            if (!CollectionUtils.isEmpty(keywordDocuments)) {
                for (KnowledgeDocumentPojo document : keywordDocuments) {
                    if (hits.size() >= MAX_HITS) {
                        break;
                    }
                    if (!knowledgeId.equals(document.getKnowledgeBaseId()) || !isDoc(document)) {
                        continue;
                    }
                    boolean exists = false;
                    for (KnowledgeSearchVo.DocumentHit hit : hits) {
                        if (hit.getId() != null && hit.getId().equals(document.getId())) {
                            exists = true;
                            break;
                        }
                    }
                    if (exists) {
                        continue;
                    }
                    KnowledgeSearchVo.DocumentHit hit = convertToDocumentHit(document);
                    if (vectorMatchedDocIds.contains(document.getId())) {
                        hit.setRelationParagraphs(
                                buildRelationParagraphs(document.getId(), vectorMatches));
                    }
                    hits.add(hit);
                }
            }
            hits.sort(
                    (hit1, hit2) -> {
                        int count1 =
                                hit1.getRelationParagraphs() == null
                                        ? 0
                                        : hit1.getRelationParagraphs().size();
                        int count2 =
                                hit2.getRelationParagraphs() == null
                                        ? 0
                                        : hit2.getRelationParagraphs().size();
                        if (count1 != count2) {
                            return Integer.compare(count2, count1);
                        }
                        return Long.compare(
                                hit2.getId() == null ? 0L : hit2.getId(),
                                hit1.getId() == null ? 0L : hit1.getId());
                    });
            result.setHits(hits);
            LOGGER.info(
                    "[knowledge-{}] 文档搜索: 向量片段={}, 向量文档={}, 关键词候选={}, 最终返回={}, 耗时={}ms",
                    knowledgeId,
                    vectorMatches.size(),
                    vectorMatchedDocIds.size(),
                    keywordDocuments == null ? 0 : keywordDocuments.size(),
                    hits.size(),
                    (System.nanoTime() - start) / 1_000_000L);
            return result;
        } catch (Exception e) {
            LOGGER.error("searchKnowledgeDocuments error, knowledgeId={}", knowledgeId, e);
            throw new IllegalStateException("searchKnowledgeDocuments error: " + e.getMessage(), e);
        }
    }

    private boolean isDoc(KnowledgeDocumentPojo document) {
        return KnowledgeEnums.DocumentType.DOC.getCode().equalsIgnoreCase(document.getType());
    }

    private List<MilvusVectorStore.VectorSearchMatch> searchVectors(
            KnowledgeBasePojo knowledgeBase, String question) {
        if (!vectorConfigService.isEnabled()
                || !StringUtils.hasText(knowledgeBase.getCollectionName())) {
            return Collections.emptyList();
        }
        try {
            List<Float> queryVector = embeddingFactory.getDefaultEmbeddingModel().embed(question);
            MilvusVectorStore store =
                    embeddingFactory.getVectorStore(knowledgeBase.getCollectionName());
            return store.search(
                    knowledgeBase.getCollectionName(),
                    embeddingFactory.getDimension(),
                    queryVector,
                    KnowledgeConstants.VECTOR_CANDIDATE_LIMIT,
                    KnowledgeConstants.VECTOR_MIN_SCORE);
        } catch (Exception e) {
            LOGGER.warn("知识库向量检索失败，降级为关键词检索, knowledgeId={}", knowledgeBase.getId(), e);
            return Collections.emptyList();
        }
    }

    private List<KnowledgeSearchVo.RelationParagraph> buildRelationParagraphs(
            Long documentId, List<MilvusVectorStore.VectorSearchMatch> matches) {
        List<String> headerPriority = java.util.Arrays.asList("h1", "h2", "h3", "h4", "h5");
        List<KnowledgeSearchVo.RelationParagraph> paragraphs =
                new ArrayList<KnowledgeSearchVo.RelationParagraph>();
        if (CollectionUtils.isEmpty(matches)) {
            return paragraphs;
        }
        for (MilvusVectorStore.VectorSearchMatch match : matches) {
            Object docIdValue = match.getMetadata().get(KnowledgeConstants.META_DOCUMENT_ID);
            if (docIdValue == null) {
                continue;
            }
            Long docId = Long.valueOf(String.valueOf(docIdValue));
            if (documentId == null || !documentId.equals(docId)) {
                continue;
            }
            String headType = "h1";
            for (String candidate : headerPriority) {
                Object value = match.getMetadata().get(candidate);
                if (value != null && StringUtils.hasText(String.valueOf(value))) {
                    headType = candidate;
                    break;
                }
            }
            paragraphs.add(
                    new KnowledgeSearchVo.RelationParagraph(
                            headType, match.getText(), match.getScore()));
        }
        return paragraphs;
    }

    private KnowledgeSearchVo.DocumentHit convertToDocumentHit(KnowledgeDocumentPojo pojo) {
        KnowledgeSearchVo.DocumentHit hit = new KnowledgeSearchVo.DocumentHit();
        hit.setId(pojo.getId());
        hit.setTitle(pojo.getName());
        hit.setVisitUrl(pojo.getVisitUrl());
        hit.setUuid(pojo.getUuid());
        return hit;
    }

    @Tool(
            name = "queryDocumentsDetail",
            value = "根据文档名称或ID查询指定知识库的文档详细信息。" + "使用前需通过可用知识库列表确认 knowledgeId。")
    public DocumentDetailVo queryDocumentsDetail(
            @P(value = "知识库ID，必须从可用知识库中选择", required = true) Long knowledgeId,
            @P(value = "要查询的文档名称列表，支持模糊匹配", required = false) List<String> documentNames,
            @P(value = "要查询的文档ID列表（documentId，非uuid）", required = false) List<Long> ids) {
        try {
            requireKnowledgeBase(knowledgeId);
            List<KnowledgeDocumentPojo> documents =
                    knowledgeDocumentMapper.selectDocumentDetails(
                            documentNames, ids, knowledgeId, Boolean.FALSE);
            if (CollectionUtils.isEmpty(documents)) {
                return new DocumentDetailVo(
                        Collections.<DocumentDetailVo.DocumentContent>emptyList());
            }
            List<DocumentDetailVo.DocumentContent> contents =
                    new ArrayList<DocumentDetailVo.DocumentContent>();
            for (KnowledgeDocumentPojo document : documents) {
                if (!knowledgeId.equals(document.getKnowledgeBaseId())) {
                    continue;
                }
                contents.add(convertToDocumentContent(document));
            }
            return new DocumentDetailVo(contents);
        } catch (Exception e) {
            LOGGER.error("queryDocumentsDetail error, knowledgeId={}", knowledgeId, e);
            throw new IllegalStateException("queryDocumentsDetail error: " + e.getMessage(), e);
        }
    }

    @Tool(
            name = "queryDocumentDetailByVisitUrl",
            value = "根据文档访问链接visitUrl查询文档详细信息，仅返回当前可访问知识库中匹配的文档。")
    public DocumentDetailVo queryDocumentDetailByVisitUrl(
            @P(value = "文档访问链接visitUrl，需传入完整链接并精确匹配", required = true) String visitUrl) {
        if (!StringUtils.hasText(visitUrl) || knowledgeBases.isEmpty()) {
            return new DocumentDetailVo(
                    "当前可访问知识库中暂无检索到该 visitUrl 对应文档",
                    Collections.<DocumentDetailVo.DocumentContent>emptyList());
        }
        List<KnowledgeDocumentPojo> matched = new ArrayList<KnowledgeDocumentPojo>();
        for (Long knowledgeId : knowledgeBases.keySet()) {
            String matchValue = resolveVisitUrlMatchValue(knowledgeId, visitUrl);
            List<KnowledgeDocumentPojo> docs =
                    knowledgeDocumentMapper.selectDocumentDetailsByVisitUrl(
                            matchValue, knowledgeId);
            if (!CollectionUtils.isEmpty(docs)) {
                for (KnowledgeDocumentPojo doc : docs) {
                    if (knowledgeId.equals(doc.getKnowledgeBaseId())) {
                        matched.add(doc);
                    }
                }
            }
        }
        if (CollectionUtils.isEmpty(matched)) {
            return new DocumentDetailVo(
                    "当前可访问知识库中暂无检索到该 visitUrl 对应文档",
                    Collections.<DocumentDetailVo.DocumentContent>emptyList());
        }
        Map<String, KnowledgeDocumentPojo> dedup =
                new LinkedHashMap<String, KnowledgeDocumentPojo>();
        for (KnowledgeDocumentPojo doc : matched) {
            String key =
                    StringUtils.hasText(doc.getVisitUrl())
                            ? doc.getVisitUrl()
                            : String.valueOf(doc.getId());
            KnowledgeDocumentPojo existing = dedup.get(key);
            if (existing == null
                    || (doc.getContentUpdatedAt() != null
                            && (existing.getContentUpdatedAt() == null
                                    || doc.getContentUpdatedAt()
                                            .after(existing.getContentUpdatedAt())))) {
                dedup.put(key, doc);
            }
        }
        List<DocumentDetailVo.DocumentContent> contents =
                new ArrayList<DocumentDetailVo.DocumentContent>();
        for (KnowledgeDocumentPojo doc : dedup.values()) {
            contents.add(convertToDocumentContent(doc));
        }
        return new DocumentDetailVo("查询成功", contents);
    }

    private String resolveVisitUrlMatchValue(Long knowledgeId, String visitUrl) {
        KnowledgeBasePojo pojo = knowledgeBases.get(knowledgeId);
        if (pojo == null) {
            return visitUrl;
        }
        if (KnowledgeEnums.KnowledgeBaseType.CUSTOM.getCode().equalsIgnoreCase(pojo.getType())) {
            return visitUrl == null ? "" : visitUrl.trim();
        }
        // 语雀链接忽略域名差异，仅按 URL path 匹配
        try {
            java.net.URI uri = new java.net.URI(visitUrl.trim());
            String path = uri.getPath();
            if (StringUtils.hasText(path)) {
                return path;
            }
        } catch (Exception ignored) {
            // 回退到原值
        }
        return visitUrl;
    }

    private DocumentDetailVo.DocumentContent convertToDocumentContent(KnowledgeDocumentPojo pojo) {
        String content = pojo.getMarkdownContent() == null ? "" : pojo.getMarkdownContent();
        int contentLength = content.length();
        boolean truncated = contentLength > DOCUMENT_CONTENT_LIMIT;
        String limited = content;
        int end = contentLength;
        if (truncated) {
            limited = content.substring(0, DOCUMENT_CONTENT_LIMIT);
            end = DOCUMENT_CONTENT_LIMIT;
        }
        return new DocumentDetailVo.DocumentContent(
                pojo.getId(), pojo.getName(), 0, end, limited, pojo.getVisitUrl());
    }

    @Tool(
            name = "browseKnowledgeDirectory",
            value = "查看指定知识库的目录结构，可获取指定目录下的子目录和文档。" + "支持通过 depth 参数指定层级深度（1=直接子级，2=子级+孙级）。")
    public KnowledgeDirectoryVo browseKnowledgeDirectory(
            @P(value = "知识库ID，必须从可用知识库中选择", required = true) Long knowledgeId,
            @P(value = "要查看的父目录UUID，根目录留空", required = false) String parentUuid,
            @P(value = "层级深度，1=直接子级，2=包含孙级，默认1", required = false) Integer depth,
            @P(value = "分页大小，默认20，最大50", required = false) Integer pageSize,
            @P(value = "页码，从0开始", required = false) Integer page) {
        try {
            requireKnowledgeBase(knowledgeId);
            int safeDepth = depth == null || depth < 1 || depth > 2 ? 1 : depth;
            int safePageSize = pageSize == null || pageSize <= 0 ? 20 : Math.min(pageSize, 50);
            int safePage = page == null || page < 0 ? 0 : page;
            KnowledgeDirectoryVo result = new KnowledgeDirectoryVo();
            result.setKnowledgeId(knowledgeId);
            result.setParentUuid(parentUuid);
            result.setDepth(safeDepth);
            result.setPageSize(safePageSize);
            result.setPage(safePage);
            String normalizedParent = StringUtils.hasText(parentUuid) ? parentUuid : null;
            int total = knowledgeDocumentMapper.countByParentUuid(normalizedParent, knowledgeId);
            result.setTotalCount(total);
            List<KnowledgeDocumentPojo> children =
                    knowledgeDocumentMapper.selectByParentUuidWithPagination(
                            normalizedParent, knowledgeId, safePageSize, safePage * safePageSize);
            List<KnowledgeDirectoryVo.DirectoryNode> nodes =
                    new ArrayList<KnowledgeDirectoryVo.DirectoryNode>();
            if (!CollectionUtils.isEmpty(children)) {
                KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
                query.setKnowledgeBaseId(knowledgeId);
                List<KnowledgeDocumentPojo> allDocuments =
                        knowledgeDocumentMapper.selectList(query);
                for (KnowledgeDocumentPojo child : children) {
                    nodes.add(convertDirectoryNode(child, allDocuments, safeDepth));
                }
            }
            result.setNodes(nodes);
            return result;
        } catch (Exception e) {
            LOGGER.error("browseKnowledgeDirectory error, knowledgeId={}", knowledgeId, e);
            throw new IllegalStateException("browseKnowledgeDirectory error: " + e.getMessage(), e);
        }
    }

    private KnowledgeDirectoryVo.DirectoryNode convertDirectoryNode(
            KnowledgeDocumentPojo document,
            List<KnowledgeDocumentPojo> allDocuments,
            int remainingDepth) {
        KnowledgeDirectoryVo.DirectoryNode node = new KnowledgeDirectoryVo.DirectoryNode();
        node.setDocumentId(document.getId());
        node.setUuid(document.getUuid());
        node.setTitle(document.getName());
        node.setType(document.getType());
        node.setParentUuid(document.getParentUuid());
        node.setVisitUrl(document.getVisitUrl());
        if (remainingDepth > 1 && allDocuments != null) {
            List<KnowledgeDirectoryVo.DirectoryNode> children =
                    new ArrayList<KnowledgeDirectoryVo.DirectoryNode>();
            for (KnowledgeDocumentPojo candidate : allDocuments) {
                if (document.getUuid() != null
                        && document.getUuid().equals(candidate.getParentUuid())
                        && !candidate.getId().equals(document.getId())) {
                    children.add(convertDirectoryNode(candidate, allDocuments, remainingDepth - 1));
                }
            }
            node.setChildren(children);
        }
        return node;
    }

    /** 合并系统提示词：注入可用知识库列表与工具使用说明。 */
    public String combineSystemPrompt(String systemPrompt) {
        return combineSystemPrompt(systemPrompt, false);
    }

    public String combineSystemPrompt(String systemPrompt, boolean inlineCitations) {
        return combineSystemPrompt(systemPrompt, getAvailableKnowledgeBases(), inlineCitations);
    }

    /** 兼容仅提供 ID 的调用方；Agent 装配使用实例方法获取真实库名。 */
    public static String combineSystemPrompt(String systemPrompt, List<Long> knowledgeIds) {
        Map<Long, String> names = new LinkedHashMap<Long, String>();
        if (knowledgeIds != null) {
            for (Long knowledgeId : knowledgeIds) {
                names.put(knowledgeId, "知识库" + knowledgeId);
            }
        }
        return combineSystemPrompt(systemPrompt, names, false);
    }

    private static String combineSystemPrompt(
            String systemPrompt, Map<Long, String> knowledgeNames, boolean inlineCitations) {
        String knowledgeInfo = "";
        if (knowledgeNames != null && !knowledgeNames.isEmpty()) {
            StringBuilder sb = new StringBuilder("## **当前可用的知识库列表**：\n");
            for (Map.Entry<Long, String> entry : knowledgeNames.entrySet()) {
                sb.append(String.format("- 知识库ID: %d, 名称: %s\n", entry.getKey(), entry.getValue()));
            }
            sb.append("\n");
            knowledgeInfo = sb.toString();
        }
        String toolPrompt =
                "# 内置知识库\n"
                        + "当前支持 agent 关联多知识库\n\n"
                        + knowledgeInfo
                        + "## 系统内置知识库工具\n"
                        + "你具备知识库检索能力的工具，如果当前现有非系统内置工具无法检索到的信息可以尝试去使用知识库工具进行检索。\n"
                        + "可通过以下工具获取信息，使用时需遵循明确的逻辑流程。\n"
                        + "在多知识库场景，你首先需要明确要搜索的知识库及对应的id，可从当前可用的知识库列表中获取：\n"
                        + "1. 【browseKnowledgeDirectory】查看指定内置知识库目录结构（含子目录和文档列表）\n"
                        + "2. 【searchKnowledgeDocuments】搜索内置知识库文档并获取基本信息（含UUID）\n"
                        + "3. 【queryDocumentsDetail】查看指定知识库的特定文档全文\n"
                        + "4. 【queryDocumentDetailByVisitUrl】根据文档访问链接visitUrl，直接获取当前可访问知识库范围内的文档全文\n\n"
                        + "## 知识库查询响应规范：\n"
                        + "- 所有信息必须来自工具查询结果，禁止虚构内容\n"
                        + (inlineCitations
                                ? "- 引用文档时使用最终回答的参考引用格式，原样保留 visitUrl，不单独展示 UUID\n"
                                : "- 引用文档时必须包含来源：《文档名》与真实URL链接，请勿回答中带有uuid信息\n")
                        + "- 未找到信息时需回复：\"暂未查找到相关文档，建议确认名称或提供更多关键词\"\n";
        return (systemPrompt == null ? "" : systemPrompt) + "\n\n" + toolPrompt;
    }
}
