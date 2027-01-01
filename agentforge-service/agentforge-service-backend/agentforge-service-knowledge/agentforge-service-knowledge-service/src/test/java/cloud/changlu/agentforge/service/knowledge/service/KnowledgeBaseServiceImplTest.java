package cloud.changlu.agentforge.service.knowledge.service;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBasePageQueryReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBaseReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeBasePageVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeInfoVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeOptionVo;
import cloud.changlu.agentforge.service.knowledge.fake.DisabledEmbeddingFactory;
import cloud.changlu.agentforge.service.knowledge.fake.InMemoryKnowledgeRepositories;
import cloud.changlu.agentforge.service.knowledge.fake.ToggleableVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeBaseServiceImpl;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeDocumentServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.custom.service.CustomKnowledgeDocumentServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.YuqueClient;
import cloud.changlu.agentforge.service.knowledge.source.yuque.service.YuqueSyncServiceImpl;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgePageResult;

import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** {@link KnowledgeBaseServiceImpl} 知识库 CRUD/分页/选项/转让/删除行为（内存 Mapper）。 */
public class KnowledgeBaseServiceImplTest {

    private InMemoryKnowledgeRepositories repos;
    private ToggleableVectorConfigService vectorConfig;
    private DisabledEmbeddingFactory embeddingFactory;
    private KnowledgeBaseServiceImpl service;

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
        CustomKnowledgeDocumentServiceImpl customDocumentService =
                new CustomKnowledgeDocumentServiceImpl(
                        repos.baseMapper(),
                        repos.documentMapper(),
                        documentService,
                        indexer,
                        embeddingFactory,
                        vectorConfig);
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
        service =
                new KnowledgeBaseServiceImpl(
                        repos.baseMapper(),
                        repos.documentMapper(),
                        repos.monitorMapper(),
                        documentService,
                        yuqueSyncService,
                        new YuqueClient(),
                        indexer,
                        embeddingFactory);
    }

    @Test
    public void shouldCreateCustomKnowledgeBaseWithCollectionName() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("我的自定义库");
        req.setDescription("desc");
        req.setType("CUSTOM");
        req.setIsPublic(0);
        Long id = service.upsertKnowledgeBase(req, 1L);
        assertNotNull(id);
        KnowledgeBasePojo pojo = repos.baseMapper().selectById(id);
        assertEquals("我的自定义库", pojo.getName());
        assertNotNull(pojo.getSlug());
        assertTrue(pojo.getCollectionName().startsWith("knowledge_custom_"));
        assertEquals(Integer.valueOf(0), pojo.getIsPublic());
    }

    @Test
    public void shouldRejectDuplicateNameOnCreate() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("重名库");
        req.setType("CUSTOM");
        service.upsertKnowledgeBase(req, 1L);
        try {
            service.upsertKnowledgeBase(req, 1L);
            fail("应当拒绝重名创建");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("同名知识库已存在"));
        }
    }

    @Test
    public void shouldUpdateExistingKnowledgeBase() {
        KnowledgeBaseReq create = new KnowledgeBaseReq();
        create.setTitle("原名称");
        create.setType("CUSTOM");
        Long id = service.upsertKnowledgeBase(create, 1L);
        KnowledgeBaseReq update = new KnowledgeBaseReq();
        update.setId(id);
        update.setTitle("新名称");
        update.setType("CUSTOM");
        update.setIsPublic(1);
        service.upsertKnowledgeBase(update, 1L);
        KnowledgeBasePojo pojo = repos.baseMapper().selectById(id);
        assertEquals("新名称", pojo.getName());
        assertEquals(Integer.valueOf(1), pojo.getIsPublic());
    }

    @Test
    public void shouldStoreYuqueConfigAsJson() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("语雀库");
        req.setType("YUQUE");
        req.setConfig(
                new java.util.LinkedHashMap<String, String>() {
                    {
                        put("url", "https://www.yuque.com/team/book");
                        put("token", "token12345678");
                    }
                });
        Long id = service.upsertKnowledgeBase(req, 1L);
        KnowledgeBasePojo pojo = repos.baseMapper().selectById(id);
        assertTrue(pojo.getSourceConfig().contains("https://www.yuque.com/team/book"));
        assertTrue(pojo.getSourceConfig().contains("token12345678"));
    }

    @Test
    public void shouldMaskYuqueTokenInInfoVo() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("语雀脱敏库");
        req.setType("YUQUE");
        req.setConfig(
                new java.util.LinkedHashMap<String, String>() {
                    {
                        put("url", "https://www.yuque.com/team/book");
                        put("token", "abcdefgh12345678");
                    }
                });
        Long id = service.upsertKnowledgeBase(req, 1L);
        KnowledgeInfoVo info = service.getKnowledgeInfo(id);
        assertTrue(info.getSourceConfig().contains("abcd"));
        assertFalse(info.getSourceConfig().contains("abcdefgh12345678"));
    }

    @Test
    public void shouldRejectYuqueWithoutConfig() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("无语雀配置");
        req.setType("YUQUE");
        try {
            service.upsertKnowledgeBase(req, 1L);
            fail("语雀配置缺失应失败");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("语雀知识库配置不能为空"));
        }
    }

    @Test
    public void shouldPageAndReturnOwnPlusPublic() {
        for (int i = 0; i < 3; i++) {
            KnowledgeBaseReq req = new KnowledgeBaseReq();
            req.setTitle("库" + i);
            req.setType("CUSTOM");
            req.setIsPublic(i == 0 ? 1 : 0);
            service.upsertKnowledgeBase(req, 1L);
        }
        KnowledgeBaseReq other = new KnowledgeBaseReq();
        other.setTitle("他人公开库");
        other.setType("CUSTOM");
        other.setIsPublic(1);
        service.upsertKnowledgeBase(other, 2L);
        KnowledgeBaseReq privateOther = new KnowledgeBaseReq();
        privateOther.setTitle("他人私有库");
        privateOther.setType("CUSTOM");
        privateOther.setIsPublic(0);
        service.upsertKnowledgeBase(privateOther, 2L);

        KnowledgeBasePageQueryReq query = new KnowledgeBasePageQueryReq();
        query.setCurrentPage(1);
        query.setPageSize(10);
        KnowledgePageResult<List<KnowledgeBasePageVo>> page =
                service.queryKnowledgeBasePage(query, 1L);
        // 自己的 3 个 + 他人公开 1 个 = 4
        assertEquals(4L, page.getTotalCount());
        assertTrue(page.getData().size() == 4);
    }

    @Test
    public void shouldReturnOptionsWithPublicSuffix() {
        KnowledgeBaseReq mine = new KnowledgeBaseReq();
        mine.setTitle("我的库");
        mine.setType("CUSTOM");
        service.upsertKnowledgeBase(mine, 1L);
        KnowledgeBaseReq publicOne = new KnowledgeBaseReq();
        publicOne.setTitle("公开库");
        publicOne.setType("YUQUE");
        publicOne.setIsPublic(1);
        publicOne.setConfig(
                new java.util.LinkedHashMap<String, String>() {
                    {
                        put("url", "https://www.yuque.com/a/b");
                        put("token", "t1");
                    }
                });
        service.upsertKnowledgeBase(publicOne, 2L);

        List<KnowledgeOptionVo<Long>> options = service.getKnowledgeBaseOptions(1L);
        assertEquals(2, options.size());
        assertEquals("我的库-自定义知识库", options.get(0).getLabel());
        assertEquals("公开库-语雀知识库-公开", options.get(1).getLabel());
    }

    @Test
    public void shouldTransferOnlyOwnKnowledgeBases() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("转让库");
        req.setType("CUSTOM");
        Long id = service.upsertKnowledgeBase(req, 1L);
        service.batchTransferKnowledgeBase(Collections.singletonList(id), 2L, 1L);
        assertEquals(Long.valueOf(2L), repos.baseMapper().selectById(id).getCreateUserId());
        try {
            service.batchTransferKnowledgeBase(Collections.singletonList(id), 3L, 1L);
            fail("非创建者不能转让");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("只能转让自己创建的知识库"));
        }
    }

    @Test
    public void shouldDeleteKnowledgeBaseAndDocuments() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("待删库");
        req.setType("CUSTOM");
        Long id = service.upsertKnowledgeBase(req, 1L);
        KnowledgeDocumentPojo doc = new KnowledgeDocumentPojo();
        doc.setKnowledgeBaseId(id);
        doc.setName("doc");
        doc.setUuid("u1");
        doc.setType("DOC");
        doc.setSourceType("CUSTOM");
        doc.setIsSyncEmbedding(0);
        repos.documentMapper().insert(doc);
        assertTrue(service.getKnowledgeInfo(id).getDocumentCount() == 1);
        service.deleteKnowledgeBaseById(id);
        assertEquals(null, repos.baseMapper().selectById(id));
        assertTrue(repos.documents.isEmpty());
    }

    @Test
    public void shouldAddAndRemoveMonitor() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("监控库");
        req.setType("YUQUE");
        req.setConfig(
                new java.util.LinkedHashMap<String, String>() {
                    {
                        put("url", "https://www.yuque.com/a/b");
                        put("token", "t1");
                    }
                });
        Long id = service.upsertKnowledgeBase(req, 1L);
        assertEquals(2, service.addMonitorSync(id, Arrays.asList("u1", "u2")).size());
        // 幂等：重复添加已存在的 uuid 返回既有记录，不新增
        assertEquals(1, service.addMonitorSync(id, Arrays.asList("u1")).size());
        assertEquals(2, service.listMonitorSync(id).size());
        assertEquals(1, service.removeMonitorSync(id, "u1"));
        assertEquals(1, service.listMonitorSync(id).size());
    }

    @Test
    public void shouldRejectInvalidType() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("非法类型");
        req.setType("LARK");
        try {
            service.upsertKnowledgeBase(req, 1L);
            fail("非法类型应失败");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("不支持的知识库类型"));
        }
    }

    @Test
    public void shouldCheckNameAvailability() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("已有库");
        req.setType("CUSTOM");
        service.upsertKnowledgeBase(req, 1L);
        assertTrue(service.isKnowledgeBaseExist("已有库"));
        assertFalse(service.isKnowledgeBaseExist("不存在库"));
        assertFalse(service.isKnowledgeBaseExist(""));
    }
}
