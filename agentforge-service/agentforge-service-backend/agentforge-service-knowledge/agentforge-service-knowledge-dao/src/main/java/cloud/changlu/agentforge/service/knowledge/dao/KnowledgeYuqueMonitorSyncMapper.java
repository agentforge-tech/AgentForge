package cloud.changlu.agentforge.service.knowledge.dao;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 语雀目录增量监控 Mapper，对应 {@code ai_knowledge_yuque_monitor_sync}。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Mapper
public interface KnowledgeYuqueMonitorSyncMapper {

    KnowledgeYuqueMonitorSyncPojo selectById(@Param("id") Long id);

    List<KnowledgeYuqueMonitorSyncPojo> selectList(KnowledgeYuqueMonitorSyncPojo query);

    KnowledgeYuqueMonitorSyncPojo selectByKnowledgeIdAndUuid(
            @Param("knowledgeId") Long knowledgeId, @Param("uuid") String uuid);

    int insert(KnowledgeYuqueMonitorSyncPojo pojo);

    int update(KnowledgeYuqueMonitorSyncPojo pojo);

    int deleteById(@Param("id") Long id);

    int deleteByKnowledgeId(@Param("knowledgeId") Long knowledgeId);

    int batchUpdateLastSyncTime(
            @Param("ids") List<Long> ids, @Param("lastSyncTime") Date lastSyncTime);
}
