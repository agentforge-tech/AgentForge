package cloud.changlu.agentforge.service.knowledge.service.agent;

import cloud.changlu.agentforge.agent.component.tool.local.LocalToolFactory;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.tool.ToolExecutor;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecifications;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBaseReq;
import cloud.changlu.agentforge.service.knowledge.fake.DisabledEmbeddingFactory;
import cloud.changlu.agentforge.service.knowledge.fake.InMemoryKnowledgeRepositories;
import cloud.changlu.agentforge.service.knowledge.fake.ToggleableVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeDocumentIndexer;
import cloud.changlu.agentforge.service.knowledge.service.agent.vo.DocumentDetailVo;
import cloud.changlu.agentforge.service.knowledge.service.agent.vo.KnowledgeDirectoryVo;
import cloud.changlu.agentforge.service.knowledge.service.agent.vo.KnowledgeSearchVo;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeBaseServiceImpl;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeDocumentServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.YuqueClient;
import cloud.changlu.agentforge.service.knowledge.source.yuque.service.YuqueSyncServiceImpl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** {@link KnowledgesTool} 多知识库工具：搜索、详情、目录、visitUrl 与提示词。 */
public class KnowledgesToolTest {

    private InMemoryKnowledgeRepositories repos;
    private ToggleableVectorConfigService vectorConfig;
    private DisabledEmbeddingFactory embeddingFactory;
    private KnowledgeBaseServiceImpl knowledgeBaseService;
    private Long kbId;
    private Long kb2Id;

    @Before
    public void setUp() {
        repos = new InMemoryKnowledgeRepositories();
        vectorConfig = new ToggleableVectorConfigService(repos, false);
        embeddingFactory = new DisabledEmbeddingFactory(vectorConfig);
        KnowledgeDocumentIndexer indexer =
                new KnowledgeDocumentIndexer(embeddingFactory, vectorConfig);
        KnowledgeDocumentServiceImpl documentService =
                new KnowledgeDocumentServiceImpl(
                        repos.baseMapper(),
                        repos.documentMapper(),
                        repos.monitorMapper(),
                        indexer,
                        embeddingFactory);
        YuqueSyncServiceImpl yuqueSyncService =
                new YuqueSyncServiceImpl(
                        repos.baseMapper(),
                        repos.documentMapper(),
                        repos.yuqueBaseMapper(),
                        repos.syncRecordMapper(),
                        repos.monitorMapper(),
                        new YuqueClient(),
                        indexer,
                        vectorConfig,
                        null);
        knowledgeBaseService =
                new KnowledgeBaseServiceImpl(
                        repos.baseMapper(),
                        repos.documentMapper(),
                        repos.monitorMapper(),
                        documentService,
                        yuqueSyncService,
                        new YuqueClient(),
                        indexer,
                        embeddingFactory);
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("知识库A");
        req.setType("CUSTOM");
        kbId = knowledgeBaseService.upsertKnowledgeBase(req, 1L);
        KnowledgeBaseReq req2 = new KnowledgeBaseReq();
        req2.setTitle("知识库B");
        req2.setType("CUSTOM");
        kb2Id = knowledgeBaseService.upsertKnowledgeBase(req2, 1L);
        // helper: (knowledgeBaseId, name, uuid, parentUuid, type, sort)
        insertDoc(kbId, "目录1", "u-dir-1", null, "DIR", 0);
        insertDoc(kbId, "接口使用手册", "u-doc-1", "u-dir-1", "DOC", 1);
        insertDoc(kbId, "用户注册流程", "u-doc-2", "u-dir-1", "DOC", 2);
        insertDoc(kb2Id, "其它库文档", "u-doc-b", null, "DOC", 0);
    }

    private void insertDoc(
            Long knowledgeBaseId,
            String name,
            String uuid,
            String parentUuid,
            String type,
            int sort) {
        KnowledgeDocumentPojo doc = new KnowledgeDocumentPojo();
        doc.setKnowledgeBaseId(knowledgeBaseId);
        doc.setName(name);
        doc.setUuid(uuid);
        doc.setParentUuid(parentUuid);
        doc.setType(type);
        doc.setSortOrder(sort);
        doc.setSourceType("CUSTOM");
        doc.setIsSyncEmbedding(0);
        doc.setMarkdownContent(name + " 的详细内容：" + ("u-doc-1".equals(uuid) ? "接口调用说明" : "登录注册流程"));
        doc.setVisitUrl("/#/knowledge/slug/" + uuid);
        repos.documentMapper().insert(doc);
    }

    private KnowledgesTool tool(Long... knowledgeIds) {
        return new KnowledgesTool(
                Arrays.asList(knowledgeIds),
                repos.baseMapper(),
                repos.documentMapper(),
                vectorConfig,
                embeddingFactory);
    }

    private JsonNode executeTool(
            Map<ToolSpecification, ToolExecutor> tools, String name, String arguments)
            throws Exception {
        ToolExecutor executor =
                tools.entrySet().stream()
                        .filter(entry -> name.equals(entry.getKey().name()))
                        .findFirst()
                        .get()
                        .getValue();
        ToolExecutionRequest request =
                ToolExecutionRequest.builder().id("test").name(name).arguments(arguments).build();
        JsonNode result = new ObjectMapper().readTree(executor.execute(request, null));
        assertTrue(name + " 应返回 JSON 对象，实际为 " + result, result.isObject());
        return result;
    }

    @Test
    public void shouldReturnStructuredJsonThroughAgentExecutors() throws Exception {
        Map<ToolSpecification, ToolExecutor> tools =
                LocalToolFactory.buildLocalToolsWithThought(
                        Collections.<Object>singletonList(tool(kbId)), true);
        String base = "{\"knowledgeId\":" + kbId;
        JsonNode directory = executeTool(tools, "browseKnowledgeDirectory", base + ",\"depth\":2}");
        assertEquals("目录1", directory.at("/nodes/0/title").asText());
        assertEquals(2, directory.at("/nodes/0/children").size());
        JsonNode search =
                executeTool(tools, "searchKnowledgeDocuments", base + ",\"question\":\"接口\"}");
        assertEquals("接口使用手册", search.at("/hits/0/title").asText());
        JsonNode hit = search.at("/hits/0");
        JsonNode detail =
                executeTool(
                        tools, "queryDocumentsDetail", base + ",\"ids\":[" + hit.get("id") + "]}");
        assertTrue(detail.at("/documents/0/content").asText().contains("接口调用说明"));
        JsonNode byUrl =
                executeTool(
                        tools,
                        "queryDocumentDetailByVisitUrl",
                        "{\"visitUrl\":" + hit.get("visitUrl") + "}");
        assertEquals(detail.at("/documents/0"), byUrl.at("/documents/0"));
    }

    @Test
    public void shouldExposeExpectedTools() {
        KnowledgesTool tool = tool(kbId);
        List<ToolSpecification> specs = ToolSpecifications.toolSpecificationsFrom(tool);
        assertEquals(4, specs.size());
        Map<String, Boolean> names = new java.util.HashMap<String, Boolean>();
        for (ToolSpecification spec : specs) names.put(spec.name(), Boolean.TRUE);
        assertTrue(names.containsKey("searchKnowledgeDocuments"));
        assertTrue(names.containsKey("queryDocumentsDetail"));
        assertTrue(names.containsKey("queryDocumentDetailByVisitUrl"));
        assertTrue(names.containsKey("browseKnowledgeDirectory"));
    }

    @Test
    public void shouldSearchKnowledgeDocumentsByKeyword() {
        KnowledgesTool tool = tool(kbId);
        KnowledgeSearchVo result = tool.searchKnowledgeDocuments(kbId, "接口");
        assertEquals(1, result.getHits().size());
        assertEquals("接口使用手册", result.getHits().get(0).getTitle());
        // 无命中时返回空
        assertTrue(tool.searchKnowledgeDocuments(kbId, "不存在的词").getHits().isEmpty());
        assertTrue(tool.searchKnowledgeDocuments(kbId, "  ").getHits().isEmpty());
    }

    @Test
    public void shouldNotSearchOtherKnowledgeBaseDocuments() {
        KnowledgesTool tool = tool(kbId);
        KnowledgeSearchVo result = tool.searchKnowledgeDocuments(kbId, "其它库文档");
        assertTrue(result.getHits().isEmpty());
    }

    @Test
    public void shouldRejectUnknownKnowledgeId() {
        KnowledgesTool tool = tool(kbId);
        try {
            tool.searchKnowledgeDocuments(Long.valueOf(9999L), "接口");
            fail("未知知识库ID应报错");
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage().contains("不存在"));
        }
    }

    @Test
    public void shouldQueryDocumentDetailByIdsAndNames() {
        KnowledgesTool tool = tool(kbId);
        DocumentDetailVo byName =
                tool.queryDocumentsDetail(kbId, Collections.singletonList("注册"), null);
        assertEquals(1, byName.getDocuments().size());
        assertEquals("用户注册流程", byName.getDocuments().get(0).getTitle());
        Long docId = byName.getDocuments().get(0).getId();
        DocumentDetailVo byId =
                tool.queryDocumentsDetail(kbId, null, Collections.singletonList(docId));
        assertEquals(1, byId.getDocuments().size());
        assertTrue(byId.getDocuments().get(0).getContent().contains("登录"));
    }

    @Test
    public void shouldQueryByVisitUrlAcrossKnowledgeBases() {
        KnowledgesTool tool = tool(kbId, kb2Id);
        DocumentDetailVo result = tool.queryDocumentDetailByVisitUrl("/#/knowledge/slug/u-doc-b");
        assertEquals(1, result.getDocuments().size());
        assertEquals("其它库文档", result.getDocuments().get(0).getTitle());
        DocumentDetailVo miss = tool.queryDocumentDetailByVisitUrl("/#/knowledge/slug/none");
        assertTrue(miss.getDocuments().isEmpty());
    }

    @Test
    public void shouldBrowseRootAndChildDirectoriesWithDepth() {
        KnowledgesTool tool = tool(kbId);
        KnowledgeDirectoryVo root = tool.browseKnowledgeDirectory(kbId, null, 1, 20, 0);
        assertEquals(1, root.getTotalCount());
        assertEquals(1, root.getNodes().size());
        assertEquals("目录1", root.getNodes().get(0).getTitle());

        KnowledgeDirectoryVo rootDepth2 = tool.browseKnowledgeDirectory(kbId, null, 2, 20, 0);
        assertEquals(2, rootDepth2.getNodes().get(0).getChildren().size());

        KnowledgeDirectoryVo child = tool.browseKnowledgeDirectory(kbId, "u-dir-1", 1, 1, 0);
        assertEquals(2, child.getTotalCount());
        assertEquals(1, child.getNodes().size());

        KnowledgeDirectoryVo childPage2 = tool.browseKnowledgeDirectory(kbId, "u-dir-1", 1, 1, 1);
        assertEquals(1, childPage2.getNodes().size());
        assertFalse(
                childPage2.getNodes().get(0).getTitle().equals(child.getNodes().get(0).getTitle()));
    }

    @Test
    public void shouldUseOnlyLoadedKnowledgeBasesForPromptAndUrlLookup() {
        insertDoc(9999L, "残留文档", "orphan", null, "DOC", 0);
        KnowledgesTool tool = tool(kbId, kb2Id, 9999L);
        String prompt = tool.combineSystemPrompt("基础提示");
        assertTrue(prompt.contains("知识库ID: " + kbId + ", 名称: 知识库A"));
        assertTrue(prompt.contains("知识库ID: " + kb2Id + ", 名称: 知识库B"));
        assertFalse(prompt.contains("9999"));
        assertTrue(
                tool.queryDocumentDetailByVisitUrl("/#/knowledge/slug/orphan")
                        .getDocuments()
                        .isEmpty());
    }

    @Test
    public void shouldCombineSystemPromptWithKnowledgeList() {
        String prompt = KnowledgesTool.combineSystemPrompt("你是助手", Collections.singletonList(kbId));
        assertTrue(prompt.contains("你是助手"));
        assertTrue(prompt.contains("当前可用的知识库列表"));
        assertTrue(prompt.contains(String.valueOf(kbId)));
        KnowledgesTool tool = tool(kbId);
        String prompt2 = tool.combineSystemPrompt("基础提示");
        assertTrue(prompt2.contains("知识库A"));
        assertTrue(prompt2.contains("《文档名》"));
        String inline = tool.combineSystemPrompt("基础提示", true);
        assertTrue(inline.contains("知识库A"));
        assertTrue(inline.contains("原样保留 visitUrl"));
        assertFalse(inline.contains("《文档名》"));
        assertEquals(kbId, tool.getAvailableKnowledgeBases().keySet().iterator().next());
    }
}
