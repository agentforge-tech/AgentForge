package cloud.changlu.agentforge.service.knowledge.dao;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Set;

/**
 * 知识库文档表 Mapper，对应 {@code ai_knowledge_document}。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Mapper
public interface KnowledgeDocumentMapper {

    KnowledgeDocumentPojo selectById(@Param("id") Long id);

    List<KnowledgeDocumentPojo> selectByIds(@Param("ids") List<Long> ids);

    List<KnowledgeDocumentPojo> selectList(KnowledgeDocumentPojo query);

    List<KnowledgeDocumentPojo> selectExportMetadata(
            @Param("knowledgeBaseId") Long knowledgeBaseId);

    String selectMarkdownContentById(@Param("id") Long id);

    KnowledgeDocumentPojo selectByKnowledgeBaseIdBookIdAndUuid(
            @Param("knowledgeBaseId") Long knowledgeBaseId,
            @Param("bookId") String bookId,
            @Param("uuid") String uuid);

    List<KnowledgeDocumentPojo> searchByKeyword(
            @Param("keyword") String keyword, @Param("knowledgeBaseId") Long knowledgeBaseId);

    Set<String> selectDocumentUuidsByKnowledgeBaseId(
            @Param("knowledgeBaseId") Long knowledgeBaseId, @Param("bookId") String bookId);

    List<KnowledgeDocumentPojo> selectUnsyncedDocumentsBySourceType(
            @Param("sourceType") String sourceType, @Param("limit") int limit);

    List<KnowledgeDocumentPojo> selectDocumentDetails(
            @Param("documentNames") List<String> documentNames,
            @Param("ids") List<Long> ids,
            @Param("knowledgeBaseId") Long knowledgeBaseId,
            @Param("exactMatch") Boolean exactMatch);

    List<KnowledgeDocumentPojo> selectDocumentDetailsByVisitUrl(
            @Param("visitUrl") String visitUrl, @Param("knowledgeBaseId") Long knowledgeBaseId);

    List<KnowledgeDocumentPojo> selectByParentUuidWithPagination(
            @Param("parentUuid") String parentUuid,
            @Param("knowledgeBaseId") Long knowledgeBaseId,
            @Param("pageSize") Integer pageSize,
            @Param("offset") Integer offset);

    int countByParentUuid(
            @Param("parentUuid") String parentUuid, @Param("knowledgeBaseId") Long knowledgeBaseId);

    int insert(KnowledgeDocumentPojo pojo);

    int update(KnowledgeDocumentPojo pojo);

    int deleteById(@Param("id") Long id);

    int batchDelete(
            @Param("knowledgeBaseId") Long knowledgeBaseId,
            @Param("documentIds") List<Long> documentIds);

    int updatePosition(
            @Param("documentId") Long documentId,
            @Param("knowledgeBaseId") Long knowledgeBaseId,
            @Param("parentUuid") String parentUuid,
            @Param("sortOrder") Integer sortOrder);

    int markEmbeddingSynced(
            @Param("documentId") Long documentId,
            @Param("name") String name,
            @Param("markdownContent") String markdownContent,
            @Param("visitUrl") String visitUrl);

    int updateSyncEmbeddingStatus(
            @Param("documentId") Long documentId,
            @Param("isSyncEmbedding") Integer isSyncEmbedding);
}
