package cloud.changlu.agentforge.service.knowledge.service;

import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentAddDirReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentAddDocReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentDeleteReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentMoveReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentUpdateReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBaseReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentDetailVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentSearchVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;
import cloud.changlu.agentforge.service.knowledge.fake.DisabledEmbeddingFactory;
import cloud.changlu.agentforge.service.knowledge.fake.InMemoryKnowledgeRepositories;
import cloud.changlu.agentforge.service.knowledge.fake.ToggleableVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeBaseServiceImpl;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeDocumentServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.custom.service.CustomKnowledgeDocumentServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.YuqueClient;
import cloud.changlu.agentforge.service.knowledge.source.yuque.service.YuqueSyncServiceImpl;

import org.junit.Before;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** {@link CustomKnowledgeDocumentServiceImpl} 目录文档 CRUD/移动/搜索/删除行为。 */
public class CustomKnowledgeDocumentServiceImplTest {

    private InMemoryKnowledgeRepositories repos;
    private CustomKnowledgeDocumentServiceImpl service;
    private KnowledgeBaseServiceImpl knowledgeBaseService;
    private Long kbId;

    @Before
    public void setUp() {
        repos = new InMemoryKnowledgeRepositories();
        ToggleableVectorConfigService vectorConfig =
                new ToggleableVectorConfigService(repos, false);
        DisabledEmbeddingFactory embeddingFactory = new DisabledEmbeddingFactory(vectorConfig);
        KnowledgeDocumentIndexer indexer =
                new KnowledgeDocumentIndexer(embeddingFactory, vectorConfig);
        KnowledgeDocumentServiceImpl documentService =
                new KnowledgeDocumentServiceImpl(
                        repos.baseMapper(),
                        repos.documentMapper(),
                        repos.monitorMapper(),
                        indexer,
                        embeddingFactory);
        service =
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
        req.setTitle("自定义文档库");
        req.setType("CUSTOM");
        kbId = knowledgeBaseService.upsertKnowledgeBase(req, 1L);
    }

    @Test
    public void shouldAddDirAndDocAndBuildTree() {
        CustomKnowledgeDocumentAddDirReq dirReq = new CustomKnowledgeDocumentAddDirReq();
        dirReq.setKnowledgeBaseId(kbId);
        dirReq.setTitle("目录A");
        CustomKnowledgeDocumentDetailVo dir = service.addDirectory(dirReq);
        assertNotNull(dir.getDocumentId());
        assertEquals("DIR", dir.getType());

        CustomKnowledgeDocumentAddDocReq docReq = new CustomKnowledgeDocumentAddDocReq();
        docReq.setKnowledgeBaseId(kbId);
        docReq.setParentUuid(dir.getUuid());
        docReq.setTitle("文档1");
        docReq.setContent("# 文档1\n正文");
        CustomKnowledgeDocumentDetailVo doc = service.addDocument(docReq);
        assertNotNull(doc.getVisitUrl());
        assertTrue(doc.getVisitUrl().contains(doc.getUuid()));
        assertEquals(doc.getDocumentId(), service.requireDocumentId(kbId, doc.getUuid()));
        org.junit.Assert.assertThrows(
                IllegalArgumentException.class,
                () -> service.requireDocumentId(kbId, dir.getUuid()));
        org.junit.Assert.assertThrows(
                IllegalArgumentException.class, () -> service.requireDocumentId(kbId, ""));

        List<DocumentTreeNodeVo> tree = service.getDocumentTree(kbId);
        assertEquals(1, tree.size());
        assertEquals("目录A", tree.get(0).getTitle());
        assertEquals(1, tree.get(0).getChildren().size());
        assertEquals("文档1", tree.get(0).getChildren().get(0).getTitle());
    }

    @Test
    public void shouldUpdateDocumentContentAndResetSyncStatus() {
        CustomKnowledgeDocumentAddDocReq docReq = new CustomKnowledgeDocumentAddDocReq();
        docReq.setKnowledgeBaseId(kbId);
        docReq.setTitle("原文档");
        docReq.setContent("原始内容");
        Long docId = service.addDocument(docReq).getDocumentId();

        CustomKnowledgeDocumentUpdateReq update = new CustomKnowledgeDocumentUpdateReq();
        update.setKnowledgeBaseId(kbId);
        update.setDocumentId(docId);
        update.setTitle("新标题");
        update.setContent("新内容");
        CustomKnowledgeDocumentDetailVo result = service.updateDocument(update);
        assertEquals("新标题", result.getTitle());
        assertEquals("新内容", result.getContent());
        assertEquals(
                Integer.valueOf(0), repos.documentMapper().selectById(docId).getIsSyncEmbedding());
    }

    @Test
    public void shouldRejectCycleWhenMoving() {
        CustomKnowledgeDocumentAddDirReq dirA = new CustomKnowledgeDocumentAddDirReq();
        dirA.setKnowledgeBaseId(kbId);
        dirA.setTitle("A");
        CustomKnowledgeDocumentDetailVo a = service.addDirectory(dirA);
        CustomKnowledgeDocumentAddDirReq dirB = new CustomKnowledgeDocumentAddDirReq();
        dirB.setKnowledgeBaseId(kbId);
        dirB.setTitle("B");
        dirB.setParentUuid(a.getUuid());
        CustomKnowledgeDocumentDetailVo b = service.addDirectory(dirB);

        CustomKnowledgeDocumentMoveReq move = new CustomKnowledgeDocumentMoveReq();
        move.setKnowledgeBaseId(kbId);
        move.setSourceUuid(a.getUuid());
        move.setTargetUuid(b.getUuid());
        move.setDropType("inner");
        try {
            service.moveDocument(move);
            fail("应阻止将父节点挂载到子节点下");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("子节点"));
        }
    }

    @Test
    public void shouldMoveSiblingOrderBeforeAfterInner() {
        CustomKnowledgeDocumentAddDirReq dirReq = new CustomKnowledgeDocumentAddDirReq();
        dirReq.setKnowledgeBaseId(kbId);
        dirReq.setTitle("目录");
        CustomKnowledgeDocumentDetailVo dir = service.addDirectory(dirReq);
        for (int i = 0; i < 3; i++) {
            CustomKnowledgeDocumentAddDocReq docReq = new CustomKnowledgeDocumentAddDocReq();
            docReq.setKnowledgeBaseId(kbId);
            docReq.setParentUuid(dir.getUuid());
            docReq.setTitle("文档" + i);
            docReq.setContent("内容" + i);
            service.addDocument(docReq);
        }
        List<DocumentTreeNodeVo> tree = service.getDocumentTree(kbId);
        List<DocumentTreeNodeVo> children = tree.get(0).getChildren();
        assertEquals("文档0", children.get(0).getTitle());
        String moveUuid = children.get(2).getUuid();
        CustomKnowledgeDocumentMoveReq move = new CustomKnowledgeDocumentMoveReq();
        move.setKnowledgeBaseId(kbId);
        move.setSourceUuid(moveUuid);
        move.setTargetUuid(children.get(0).getUuid());
        move.setDropType("before");
        service.moveDocument(move);
        List<DocumentTreeNodeVo> after = service.getDocumentTree(kbId).get(0).getChildren();
        assertEquals("文档2", after.get(0).getTitle());
    }

    @Test
    public void shouldSearchByKeywordInTitleAndContent() {
        CustomKnowledgeDocumentAddDocReq docReq = new CustomKnowledgeDocumentAddDocReq();
        docReq.setKnowledgeBaseId(kbId);
        docReq.setTitle("向量检索说明");
        docReq.setContent("讲解 Milvus 向量数据库的基础使用");
        service.addDocument(docReq);
        CustomKnowledgeDocumentAddDocReq other = new CustomKnowledgeDocumentAddDocReq();
        other.setKnowledgeBaseId(kbId);
        other.setTitle("无关文档");
        other.setContent("这里没有任何相关内容");
        service.addDocument(other);

        List<CustomKnowledgeDocumentSearchVo> hits = service.searchDocuments(kbId, "Milvus", 10);
        assertEquals(1, hits.size());
        assertEquals("向量检索说明", hits.get(0).getTitle());
        assertTrue(hits.get(0).getSnippet().contains("Milvus"));
        assertTrue(service.searchDocuments(kbId, "  ", 10).isEmpty());
    }

    @Test
    public void shouldDeleteDocumentWithSubtree() {
        CustomKnowledgeDocumentAddDirReq dirReq = new CustomKnowledgeDocumentAddDirReq();
        dirReq.setKnowledgeBaseId(kbId);
        dirReq.setTitle("要删目录");
        CustomKnowledgeDocumentDetailVo dir = service.addDirectory(dirReq);
        CustomKnowledgeDocumentAddDocReq docReq = new CustomKnowledgeDocumentAddDocReq();
        docReq.setKnowledgeBaseId(kbId);
        docReq.setParentUuid(dir.getUuid());
        docReq.setTitle("子文档");
        docReq.setContent("x");
        service.addDocument(docReq);

        CustomKnowledgeDocumentDeleteReq delete = new CustomKnowledgeDocumentDeleteReq();
        delete.setKnowledgeBaseId(kbId);
        delete.setDocumentId(dir.getDocumentId());
        assertEquals(2, service.deleteDocument(delete));
        assertTrue(service.getDocumentTree(kbId).isEmpty());
    }

    @Test
    public void shouldRejectCustomOperationsOnYuqueKnowledgeBase() {
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("语雀库");
        req.setType("YUQUE");
        req.setConfig(
                new java.util.LinkedHashMap<String, String>() {
                    {
                        put("url", "https://www.yuque.com/a/b");
                        put("token", "t1");
                    }
                });
        Long yuqueId = knowledgeBaseService.upsertKnowledgeBase(req, 1L);
        try {
            service.getDocumentTree(yuqueId);
            fail("语雀知识库不应走自定义文档接口");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("不是自定义知识库"));
        }
    }

    @Test
    public void shouldSyncEmbeddingBeNoopWhenVectorDisabled() {
        CustomKnowledgeDocumentAddDocReq docReq = new CustomKnowledgeDocumentAddDocReq();
        docReq.setKnowledgeBaseId(kbId);
        docReq.setTitle("文档");
        docReq.setContent("正文");
        Long docId = service.addDocument(docReq).getDocumentId();
        assertTrue(service.syncCustomDocumentEmbedding(docId));
    }
}
