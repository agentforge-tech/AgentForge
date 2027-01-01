package cloud.changlu.agentforge.service.knowledge.service;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueSyncRecordPojo;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBaseReq;
import cloud.changlu.agentforge.service.knowledge.fake.DisabledEmbeddingFactory;
import cloud.changlu.agentforge.service.knowledge.fake.InMemoryKnowledgeRepositories;
import cloud.changlu.agentforge.service.knowledge.fake.ToggleableVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeBaseServiceImpl;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeDocumentServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.YuqueClient;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.ArticleResponse;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.RecentUpdatedDoc;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.TocItem;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.YuQueKnowledgeBaseInfo;
import cloud.changlu.agentforge.service.knowledge.source.yuque.service.YuqueSyncServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.yuque.task.YuqueIncrementalSyncTask;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** {@link YuqueSyncServiceImpl} 全量/目录/文档同步与增量监控（Stub 语雀客户端，同步执行器）。 */
public class YuqueSyncServiceImplTest {

    private InMemoryKnowledgeRepositories repos;
    private ToggleableVectorConfigService vectorConfig;
    private DisabledEmbeddingFactory embeddingFactory;
    private KnowledgeDocumentIndexer indexer;
    private KnowledgeDocumentServiceImpl documentService;
    private YuqueSyncServiceImpl syncService;
    private Long kbId;
    private KnowledgeBaseServiceImpl knowledgeBaseService;

    private static class StubYuqueClient extends YuqueClient {
        int loads;
        YuQueKnowledgeBaseInfo info;
        ArticleResponse article;
        List<RecentUpdatedDoc> recent = new ArrayList<RecentUpdatedDoc>();

        @Override
        public YuQueKnowledgeBaseInfo getKnowledgeBaseInfo(String url, String token) {
            loads++;
            return info;
        }

        @Override
        public ArticleResponse getDocMarkdown(
                String articleUrl, String bookId, String host, String token) {
            return article;
        }

        @Override
        public List<RecentUpdatedDoc> getRecentUpdatedDocs(
                String bookId, String host, String token) {
            return recent;
        }
    }

    private StubYuqueClient stubClient;

    private static Executor directExecutor() {
        return new Executor() {
            @Override
            public void execute(Runnable command) {
                command.run();
            }
        };
    }

    private static TocItem toc(
            String uuid, String title, String url, String type, String parentUuid) {
        TocItem item = new TocItem();
        item.setUuid(uuid);
        item.setTitle(title);
        item.setUrl(url);
        item.setType(type);
        item.setParent_uuid(parentUuid);
        return item;
    }

    private static ArticleResponse article(String markdown, String updatedAt) {
        ArticleResponse response = new ArticleResponse();
        ArticleResponse.ArticleData data = new ArticleResponse.ArticleData();
        data.setSourcecode(markdown);
        data.setContent(markdown);
        data.setCreatedAt(updatedAt);
        data.setContentUpdatedAt(updatedAt);
        data.setPublishedAt(updatedAt);
        data.setFirstPublishedAt(updatedAt);
        data.setType("doc");
        response.setData(data);
        return response;
    }

    @Before
    public void setUp() {
        repos = new InMemoryKnowledgeRepositories();
        vectorConfig = new ToggleableVectorConfigService(repos, false);
        embeddingFactory = new DisabledEmbeddingFactory(vectorConfig);
        indexer = new KnowledgeDocumentIndexer(embeddingFactory, vectorConfig);
        documentService =
                new KnowledgeDocumentServiceImpl(
                        repos.baseMapper(),
                        repos.documentMapper(),
                        repos.monitorMapper(),
                        indexer,
                        embeddingFactory);
        stubClient = new StubYuqueClient();
        syncService =
                new YuqueSyncServiceImpl(
                        repos.baseMapper(),
                        repos.documentMapper(),
                        repos.yuqueBaseMapper(),
                        repos.syncRecordMapper(),
                        repos.monitorMapper(),
                        stubClient,
                        indexer,
                        vectorConfig,
                        directExecutor());
        knowledgeBaseService =
                new KnowledgeBaseServiceImpl(
                        repos.baseMapper(),
                        repos.documentMapper(),
                        repos.monitorMapper(),
                        documentService,
                        syncService,
                        stubClient,
                        indexer,
                        embeddingFactory);
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("语雀同步库");
        req.setType("YUQUE");
        req.setConfig(
                new java.util.LinkedHashMap<String, String>() {
                    {
                        put("url", "https://dtstack.yuque.com/rd-center/book");
                        put("token", "token123");
                    }
                });
        kbId = knowledgeBaseService.upsertKnowledgeBase(req, 1L);
    }

    @Test
    public void shouldRefreshYuqueTocOnlyOnDemand() {
        prepareInfo();
        assertTrue(!knowledgeBaseService.getYuQueKnowledgeTree(kbId, false).isEmpty());
        knowledgeBaseService.getYuQueKnowledgeTree(kbId, false);
        assertEquals(1, stubClient.loads);
        knowledgeBaseService.getYuQueKnowledgeTree(kbId, true);
        assertEquals(2, stubClient.loads);
    }

    private void prepareInfo() {
        YuQueKnowledgeBaseInfo info = new YuQueKnowledgeBaseInfo();
        info.setBookId("book-1");
        info.setBookName("RD中心");
        info.setNamespace("rd-center");
        info.setHost("www.yuque.com");
        info.setTocList(
                Arrays.asList(
                        toc("toc-dir", "说明目录", "", "TITLE", ""),
                        toc("toc-doc-1", "接口文档", "doc-1", "DOC", "toc-dir"),
                        toc("toc-doc-2", "部署文档", "doc-2", "DOC", "toc-dir"),
                        toc("toc-link", "外部链接", "https://example.com", "LINK", "")));
        stubClient.info = info;
    }

    @Test
    public void shouldAccumulateProgressAcrossFullAndPartialBatches() {
        prepareInfo();
        stubClient.info.setTocList(
                Arrays.asList(
                        toc("d1", "文档1", "doc-1", "DOC", ""),
                        toc("d2", "文档2", "doc-2", "DOC", ""),
                        toc("d3", "文档3", "doc-3", "DOC", ""),
                        toc("d4", "文档4", "doc-4", "DOC", ""),
                        toc("d5", "文档5", "doc-5", "DOC", ""),
                        toc("d6", "文档6", "doc-6", "DOC", "")));
        stubClient.article = article("# 文档\n正文", "2026-12-27T10:00:00.000Z");
        Long recordId = syncService.startAsyncFullSync(kbId);
        KnowledgeYuqueSyncRecordPojo record = repos.syncRecordMapper().selectById(recordId);
        assertEquals("SUCCESS", record.getStatus());
        assertEquals(Integer.valueOf(6), record.getSyncedDocuments());
    }

    @Test
    public void shouldFullSyncDocumentsAndRecordSuccess() {
        prepareInfo();
        stubClient.article = article("# 接口文档\n接口说明正文", "2026-12-27T10:00:00.000Z");
        Long recordId = syncService.startAsyncFullSync(kbId);

        KnowledgeYuqueSyncRecordPojo record = repos.syncRecordMapper().selectById(recordId);
        assertEquals("FULL", record.getType());
        assertEquals("SUCCESS", record.getStatus());
        assertEquals(Integer.valueOf(4), record.getTotalDocuments());
        assertEquals(Integer.valueOf(4), record.getSyncedDocuments());

        List<KnowledgeDocumentPojo> docs =
                repos.documentMapper()
                        .selectList(
                                new KnowledgeDocumentPojo() {
                                    {
                                        setKnowledgeBaseId(kbId);
                                    }
                                });
        assertEquals(4, docs.size());
        boolean foundDoc = false;
        for (KnowledgeDocumentPojo doc : docs) {
            if ("toc-doc-1".equals(doc.getUuid())) {
                foundDoc = true;
                assertEquals("接口文档", doc.getName());
                assertTrue(doc.getMarkdownContent().contains("接口说明正文"));
                assertTrue(doc.getVisitUrl().contains("https://www.yuque.com/rd-center/doc-1"));
                assertEquals("book-1", doc.getBookId());
                assertEquals("YUQUE", doc.getSourceType());
            }
        }
        assertTrue(foundDoc);
        // 知识库 toc 已更新
        KnowledgeBasePojo kb = repos.baseMapper().selectById(kbId);
        assertNotNull(kb.getToc());
        // yuque_base 同步落库
        assertEquals("RD中心", repos.yuqueBaseMapper().selectByBookId("book-1").getName());
    }

    @Test
    public void shouldDirectorySyncOnlySubtree() {
        prepareInfo();
        stubClient.article = article("# 接口文档\n接口说明正文", "2026-12-27T10:00:00.000Z");
        Long recordId = syncService.startAsyncDirectorySync(kbId, "toc-dir");
        KnowledgeYuqueSyncRecordPojo record = repos.syncRecordMapper().selectById(recordId);
        assertEquals("DIRECTORY", record.getType());
        assertEquals("SUCCESS", record.getStatus());
        assertEquals(Integer.valueOf(3), record.getTotalDocuments());
        assertEquals(3, repos.documents.size());
    }

    @Test
    public void shouldDocumentSyncOnlySelectedUuids() {
        prepareInfo();
        stubClient.article = article("# 部署文档\n部署正文", "2026-12-27T10:00:00.000Z");
        Long recordId =
                syncService.startAsyncDocumentSync(kbId, Collections.singletonList("toc-doc-2"));
        KnowledgeYuqueSyncRecordPojo record = repos.syncRecordMapper().selectById(recordId);
        assertEquals("DOCUMENT", record.getType());
        assertEquals("SUCCESS", record.getStatus());
        assertEquals(Integer.valueOf(1), record.getTotalDocuments());
        assertEquals(1, repos.documents.size());
        assertEquals("部署文档", repos.documents.values().iterator().next().getName());
    }

    @Test
    public void shouldFullSyncUpdateExistingDocumentInsteadOfDuplicate() {
        prepareInfo();
        stubClient.article = article("旧内容", "2026-12-27T10:00:00.000Z");
        syncService.startAsyncFullSync(kbId);
        int sizeAfterFirst = repos.documents.size();
        stubClient.article = article("新内容", "2026-12-27T11:00:00.000Z");
        syncService.startAsyncFullSync(kbId);
        assertEquals(sizeAfterFirst, repos.documents.size());
        boolean updated = false;
        for (KnowledgeDocumentPojo doc : repos.documents.values()) {
            if ("toc-doc-1".equals(doc.getUuid()) && "新内容".equals(doc.getMarkdownContent())) {
                updated = true;
            }
        }
        assertTrue(updated);
    }

    @Test
    public void shouldIncrementalSyncAddNewAndRemoveDeletedUnderMonitor() {
        // 初次全量同步
        prepareInfo();
        stubClient.article = article("# 文档\n正文", "2026-12-20T10:00:00.000Z");
        syncService.startAsyncFullSync(kbId);

        // 模拟 12-25 之后：语雀目录下新增 toc-doc-3 并删除 toc-doc-2
        YuQueKnowledgeBaseInfo updated = new YuQueKnowledgeBaseInfo();
        updated.setBookId("book-1");
        updated.setBookName("RD中心");
        updated.setNamespace("rd-center");
        updated.setHost("www.yuque.com");
        updated.setTocList(
                Arrays.asList(
                        toc("toc-dir", "说明目录", "", "TITLE", ""),
                        toc("toc-doc-1", "接口文档", "doc-1", "DOC", "toc-dir"),
                        toc("toc-doc-3", "新增文档", "doc-3", "DOC", "toc-dir")));
        stubClient.info = updated;
        RecentUpdatedDoc recent1 = new RecentUpdatedDoc();
        recent1.setSlug("doc-3");
        recent1.setPublishedAt("2026-12-26T10:00:00.000Z");
        stubClient.recent = Collections.singletonList(recent1);

        cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo
                monitor =
                        new cloud.changlu.agentforge.service.knowledge.domain.pojo
                                .KnowledgeYuqueMonitorSyncPojo();
        monitor.setId(1L);
        monitor.setKnowledgeId(kbId);
        monitor.setMonitorUuid("toc-dir");
        monitor.setMonitorStatus(1);
        java.util.Date last = null;
        try {
            last =
                    cloud.changlu.agentforge.service.knowledge.source.yuque.client.support
                            .ISO8601DateUtils.parse("2026-12-25T00:00:00.000Z");
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        monitor.setLastSyncTime(last);
        repos.monitorMapper().insert(monitor);

        YuqueIncrementalSyncTask task =
                new YuqueIncrementalSyncTask(repos.monitorMapper(), knowledgeBaseService);
        task.executeIncrementalSync();

        List<KnowledgeDocumentPojo> docs =
                repos.documentMapper()
                        .selectList(
                                new KnowledgeDocumentPojo() {
                                    {
                                        setKnowledgeBaseId(kbId);
                                    }
                                });
        boolean hasNew = false;
        boolean hasDeleted = false;
        for (KnowledgeDocumentPojo doc : docs) {
            if ("toc-doc-3".equals(doc.getUuid())) hasNew = true;
            if ("toc-doc-2".equals(doc.getUuid())) hasDeleted = true;
        }
        assertTrue("新增文档应被同步", hasNew);
        assertTrue("已删除文档应被清理", !hasDeleted);
        assertTrue(monitor.getLastSyncTime().after(last));
        java.util.Date checkpoint = monitor.getLastSyncTime();
        task.executeIncrementalSync();
        assertEquals(checkpoint, monitor.getLastSyncTime());
    }
}
