package cloud.changlu.agentforge.service.knowledge.dao;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueBasePojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 语雀知识库基础表 Mapper，对应 {@code ai_knowledge_yuque_base}。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Mapper
public interface KnowledgeYuqueBaseMapper {

    KnowledgeYuqueBasePojo selectById(@Param("id") Long id);

    KnowledgeYuqueBasePojo selectByBookId(@Param("bookId") String bookId);

    int insert(KnowledgeYuqueBasePojo pojo);

    int update(KnowledgeYuqueBasePojo pojo);
}
