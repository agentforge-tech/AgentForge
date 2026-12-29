package cloud.changlu.agentforge.service.knowledge.dao;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueSyncRecordPojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 知识库同步记录 Mapper，对应 {@code ai_knowledge_sync_record}。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Mapper
public interface KnowledgeYuqueSyncRecordMapper {

    KnowledgeYuqueSyncRecordPojo selectById(@Param("id") Long id);

    int insert(KnowledgeYuqueSyncRecordPojo pojo);

    int update(KnowledgeYuqueSyncRecordPojo pojo);
}
