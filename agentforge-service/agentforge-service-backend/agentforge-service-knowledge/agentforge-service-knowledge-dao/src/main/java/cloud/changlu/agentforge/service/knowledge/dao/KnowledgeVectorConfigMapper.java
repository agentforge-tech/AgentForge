package cloud.changlu.agentforge.service.knowledge.dao;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeVectorConfigPojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 知识库向量化持久化配置 Mapper，对应 {@code ai_knowledge_vector_config}。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Mapper
public interface KnowledgeVectorConfigMapper {

    KnowledgeVectorConfigPojo selectByKey(@Param("configKey") String configKey);

    int insert(KnowledgeVectorConfigPojo pojo);

    int updateByKey(KnowledgeVectorConfigPojo pojo);
}
