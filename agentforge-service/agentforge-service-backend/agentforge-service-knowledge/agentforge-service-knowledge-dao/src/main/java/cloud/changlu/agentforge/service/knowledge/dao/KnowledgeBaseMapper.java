package cloud.changlu.agentforge.service.knowledge.dao;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 知识库主表 Mapper，对应 {@code ai_knowledge_base}。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Mapper
public interface KnowledgeBaseMapper {

    KnowledgeBasePojo selectById(@Param("id") Long id);

    KnowledgeBasePojo selectBySlug(@Param("slug") String slug);

    List<KnowledgeBasePojo> selectByIds(@Param("ids") List<Long> ids);

    List<KnowledgeBasePojo> selectList(KnowledgeBasePojo query);

    List<KnowledgeBasePojo> selectListWithOpen(@Param("createUserId") Long createUserId);

    List<KnowledgeBasePojo> selectByTitle(@Param("name") String name);

    long selectCount(
            @Param("name") String name,
            @Param("type") String type,
            @Param("isPublic") Integer isPublic,
            @Param("createUserId") Long createUserId);

    List<KnowledgeBasePojo> selectPage(
            @Param("name") String name,
            @Param("type") String type,
            @Param("isPublic") Integer isPublic,
            @Param("createUserId") Long createUserId,
            @Param("start") int start,
            @Param("pageSize") int pageSize);

    int insert(KnowledgeBasePojo pojo);

    int update(KnowledgeBasePojo pojo);

    int deleteById(@Param("id") Long id);

    int batchTransfer(
            @Param("ids") List<Long> ids,
            @Param("targetUserId") Long targetUserId,
            @Param("modifyTime") Date modifyTime);

    int updateToc(
            @Param("id") Long id, @Param("toc") String toc, @Param("modifyTime") Date modifyTime);
}
