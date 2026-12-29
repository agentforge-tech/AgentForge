package cloud.changlu.agentforge.service.knowledge.controller;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBaseReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeMonitorAddReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeMonitorRemoveReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeSyncReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeDocumentContentDetailVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeInfoVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeOptionVo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeBaseService;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/** {@link KnowledgeBaseController} 路由方法委托与参数传递。 */
public class KnowledgeBaseControllerTest {

    private static class StubKnowledgeBaseService implements KnowledgeBaseService {
        Long upsertedId;
        List<String> calls = new ArrayList<String>();

        @Override
        public cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo
                selectKnowledgeBaseById(Long id) {
            return null;
        }

        @Override
        public List<KnowledgeInfoVo> selectKnowledgeBaseList(Long createUserId) {
            return Collections.singletonList(new KnowledgeInfoVo());
        }

        @Override
        public List<cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo>
                selectKnowledgeBaseList(
                        cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo
                                query) {
            return null;
        }

        @Override
        public KnowledgeInfoVo getKnowledgeInfo(Long knowledgeBaseId) {
            KnowledgeInfoVo vo = new KnowledgeInfoVo();
            vo.setId(knowledgeBaseId);
            return vo;
        }

        @Override
        public KnowledgeInfoVo getKnowledgeInfoBySlug(String slug) {
            return new KnowledgeInfoVo();
        }

        @Override
        public boolean isKnowledgeBaseExist(String name) {
            return "exists".equals(name);
        }

        @Override
        public Long upsertKnowledgeBase(KnowledgeBaseReq req, Long createUserId) {
            upsertedId = 1L;
            return 1L;
        }

        @Override
        public int deleteKnowledgeBaseById(Long id) {
            return 1;
        }

        @Override
        public int batchTransferKnowledgeBase(
                List<Long> ids, Long targetUserId, Long currentUserId) {
            calls.add("transfer");
            return ids.size();
        }

        @Override
        public int batchDeleteDocuments(Long knowledgeBaseId, List<Long> documentIds) {
            return documentIds.size();
        }

        @Override
        public cloud.changlu.agentforge.service.knowledge.support.KnowledgePageResult<
                        List<
                                cloud.changlu.agentforge.service.knowledge.domain.vo
                                        .KnowledgeBasePageVo>>
                queryKnowledgeBasePage(
                        cloud.changlu.agentforge.service.knowledge.domain.req
                                        .KnowledgeBasePageQueryReq
                                req,
                        Long currentUserId) {
            return null;
        }

        @Override
        public List<KnowledgeOptionVo<Long>> getKnowledgeBaseOptions(Long createUserId) {
            return new ArrayList<KnowledgeOptionVo<Long>>();
        }

        @Override
        public List<cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo>
                getKnowledgeBaseTree(Long knowledgeBaseId) {
            return new ArrayList<
                    cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo>();
        }

        @Override
        public List<cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo>
                getYuQueKnowledgeTree(Long knowledgeBaseId, boolean isForce) {
            return new ArrayList<
                    cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo>();
        }

        @Override
        public Long startAsyncSync(KnowledgeSyncReq req) {
            return 88L;
        }

        @Override
        public List<KnowledgeYuqueMonitorSyncPojo> addMonitorSync(
                Long knowledgeBaseId, List<String> uuids) {
            return Collections.singletonList(new KnowledgeYuqueMonitorSyncPojo());
        }

        @Override
        public int removeMonitorSync(Long knowledgeBaseId, String uuid) {
            return 1;
        }

        @Override
        public List<KnowledgeYuqueMonitorSyncPojo> listMonitorSync(Long knowledgeBaseId) {
            return new ArrayList<KnowledgeYuqueMonitorSyncPojo>();
        }

        @Override
        public void monitorYuqueKnowledgeSync(
                Long knowledgeBaseId,
                List<String> uuids,
                List<KnowledgeYuqueMonitorSyncPojo> monitors) {}

        @Override
        public String getCombinedMarkdownContent(Long knowledgeBaseId, List<Long> documentIds) {
            return "combined";
        }

        @Override
        public KnowledgeDocumentContentDetailVo getDocumentContentDetail(
                Long knowledgeBaseId, List<Long> documentIds) {
            return new KnowledgeDocumentContentDetailVo("t", "c", "u");
        }

        @Override
        public Map<Long, Integer> getDocumentCountMap(List<Long> knowledgeBaseIds) {
            return Collections.emptyMap();
        }
    }

    @Test
    public void shouldDelegateControllerOperations() {
        StubKnowledgeBaseService stub = new StubKnowledgeBaseService();
        KnowledgeBaseController controller = new KnowledgeBaseController(stub);
        KnowledgeBaseReq req = new KnowledgeBaseReq();
        req.setTitle("n");
        req.setType("CUSTOM");
        assertEquals(Long.valueOf(1L), controller.upsert(req));
        assertEquals(Boolean.FALSE, controller.checkNameAvailable("exists"));
        assertEquals(Boolean.TRUE, controller.checkNameAvailable("free"));
        assertEquals(Boolean.FALSE, controller.checkNameAvailable("  "));
        assertEquals(Integer.valueOf(1), controller.delete(Long.valueOf(1L)));
        KnowledgeMonitorAddReq addReq = new KnowledgeMonitorAddReq();
        addReq.setKnowledgeBaseId(1L);
        addReq.setUuids(Arrays.asList("u"));
        assertEquals(1, controller.addMonitor(addReq).size());
        KnowledgeMonitorRemoveReq removeReq = new KnowledgeMonitorRemoveReq();
        removeReq.setKnowledgeBaseId(1L);
        removeReq.setUuid("u");
        assertEquals(Integer.valueOf(1), controller.removeMonitor(removeReq));
        assertNotNull(controller.getInfo(Long.valueOf(5L)));
    }
}
