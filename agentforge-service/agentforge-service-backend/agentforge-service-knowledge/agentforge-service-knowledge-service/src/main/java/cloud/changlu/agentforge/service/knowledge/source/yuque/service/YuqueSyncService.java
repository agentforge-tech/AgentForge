package cloud.changlu.agentforge.service.knowledge.source.yuque.service;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;

import java.util.List;

/** 语雀知识库同步业务接口。 */
public interface YuqueSyncService {

    /**
     * 异步全量同步语雀知识库目录下的全部节点。
     *
     * @param knowledgeBaseId 语雀知识库 ID
     * @return 同步记录 ID
     */
    Long startAsyncFullSync(Long knowledgeBaseId);

    /**
     * 异步同步指定目录及其子节点。
     *
     * @param knowledgeBaseId 语雀知识库 ID
     * @param uuid 目录节点 UUID
     * @return 同步记录 ID
     */
    Long startAsyncDirectorySync(Long knowledgeBaseId, String uuid);

    /**
     * 异步同步指定 UUID 的语雀文档。
     *
     * @param knowledgeBaseId 语雀知识库 ID
     * @param uuids 待同步文档 UUID 列表
     * @return 同步记录 ID
     */
    Long startAsyncDocumentSync(Long knowledgeBaseId, List<String> uuids);

    /**
     * 根据监控目录执行增量同步，处理新增、更新和已删除节点。
     *
     * @param knowledgeBaseId 语雀知识库 ID
     * @param uuids 已配置的监控目录 UUID 列表
     * @param monitors 对应的监控记录，用于更新最后同步时间
     */
    void monitorYuqueKnowledgeSync(
            Long knowledgeBaseId, List<String> uuids, List<KnowledgeYuqueMonitorSyncPojo> monitors);
}
