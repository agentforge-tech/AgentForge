package cloud.changlu.agentforge.service.knowledge.service;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBasePageQueryReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBaseReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeSyncReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeBasePageVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeDocumentContentDetailVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeInfoVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeOptionVo;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgePageResult;

import java.util.List;
import java.util.Map;

/**
 * 通用知识库服务接口。
 *
 * @author changlu
 * @since 2026-12-27
 */
public interface KnowledgeBaseService {

    KnowledgeBasePojo selectKnowledgeBaseById(Long id);

    List<KnowledgeInfoVo> selectKnowledgeBaseList(Long createUserId);

    List<KnowledgeBasePojo> selectKnowledgeBaseList(KnowledgeBasePojo query);

    KnowledgeInfoVo getKnowledgeInfo(Long knowledgeBaseId);

    KnowledgeInfoVo getKnowledgeInfoBySlug(String slug);

    boolean isKnowledgeBaseExist(String name);

    Long upsertKnowledgeBase(KnowledgeBaseReq req, Long createUserId);

    int deleteKnowledgeBaseById(Long id);

    int batchTransferKnowledgeBase(
            List<Long> knowledgeBaseIds, Long targetUserId, Long currentUserId);

    int batchDeleteDocuments(Long knowledgeBaseId, List<Long> documentIds);

    /** 分页查询知识库列表（自己的 + 公开的）。 */
    KnowledgePageResult<List<KnowledgeBasePageVo>> queryKnowledgeBasePage(
            KnowledgeBasePageQueryReq req, Long currentUserId);

    List<KnowledgeOptionVo<Long>> getKnowledgeBaseOptions(Long createUserId);

    List<DocumentTreeNodeVo> getKnowledgeBaseTree(Long knowledgeBaseId);

    List<DocumentTreeNodeVo> getYuQueKnowledgeTree(Long knowledgeBaseId, boolean isForce);

    Long startAsyncSync(KnowledgeSyncReq req);

    List<KnowledgeYuqueMonitorSyncPojo> addMonitorSync(Long knowledgeBaseId, List<String> uuids);

    int removeMonitorSync(Long knowledgeBaseId, String uuid);

    List<KnowledgeYuqueMonitorSyncPojo> listMonitorSync(Long knowledgeBaseId);

    void monitorYuqueKnowledgeSync(
            Long knowledgeBaseId, List<String> uuids, List<KnowledgeYuqueMonitorSyncPojo> monitors);

    String getCombinedMarkdownContent(Long knowledgeBaseId, List<Long> documentIds);

    KnowledgeDocumentContentDetailVo getDocumentContentDetail(
            Long knowledgeBaseId, List<Long> documentIds);

    Map<Long, Integer> getDocumentCountMap(List<Long> knowledgeBaseIds);
}
