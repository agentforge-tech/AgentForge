package cloud.changlu.agentforge.service.knowledge.source.custom.service;

import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentAddDirReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentAddDocReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentDeleteReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentMoveReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentUpdateReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentDetailVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentSearchVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;

import java.util.List;

/** 自定义知识库文档业务接口。 */
public interface CustomKnowledgeDocumentService {

    /**
     * 获取自定义知识库的文档目录树。
     *
     * @param knowledgeBaseId 自定义知识库 ID
     * @return 按目录层级和排序组织的文档树
     */
    List<DocumentTreeNodeVo> getDocumentTree(Long knowledgeBaseId);

    /**
     * 按 UUID 定位当前自定义知识库中的正文文档，供资源上传使用。
     *
     * @param knowledgeBaseId 自定义知识库 ID
     * @param documentUuid 文档 UUID
     * @return 文档数据库 ID，不存在或为目录时抛出异常
     */
    Long requireDocumentId(Long knowledgeBaseId, String documentUuid);

    /**
     * 新增目录节点。
     *
     * @param request 目录名称及父目录信息
     * @return 新增目录详情
     */
    CustomKnowledgeDocumentDetailVo addDirectory(CustomKnowledgeDocumentAddDirReq request);

    /**
     * 新增 Markdown 文档。
     *
     * @param request 文档名称、父目录和正文内容
     * @return 新增文档详情
     */
    CustomKnowledgeDocumentDetailVo addDocument(CustomKnowledgeDocumentAddDocReq request);

    /**
     * 更新文档或目录信息；文档内容变化时会标记为待向量同步。
     *
     * @param request 文档 ID、名称、父目录及内容更新信息
     * @return 更新后的文档详情
     */
    CustomKnowledgeDocumentDetailVo updateDocument(CustomKnowledgeDocumentUpdateReq request);

    /**
     * 移动目录或文档节点，并重新计算同级节点排序。
     *
     * @param request 源节点、目标节点及移动位置
     * @return 移动后的节点详情
     */
    CustomKnowledgeDocumentDetailVo moveDocument(CustomKnowledgeDocumentMoveReq request);

    /**
     * 查询单篇自定义知识库文档详情。
     *
     * @param knowledgeBaseId 自定义知识库 ID
     * @param documentId 文档 ID
     * @return 文档详情
     */
    CustomKnowledgeDocumentDetailVo getDocumentDetail(Long knowledgeBaseId, Long documentId);

    /**
     * 对自定义知识库执行关键词与语义混合搜索。
     *
     * @param knowledgeBaseId 自定义知识库 ID
     * @param keyword 搜索关键词
     * @param limit 最大返回数量
     * @return 搜索结果列表
     */
    List<CustomKnowledgeDocumentSearchVo> searchDocuments(
            Long knowledgeBaseId, String keyword, Integer limit);

    /**
     * 删除文档及其子树，并清理对应向量。
     *
     * @param request 待删除文档及知识库信息
     * @return 实际删除的文档数量
     */
    int deleteDocument(CustomKnowledgeDocumentDeleteReq request);

    /**
     * 同步指定自定义文档的 Embedding 向量。
     *
     * @param documentId 文档 ID
     * @return 是否同步成功
     */
    boolean syncCustomDocumentEmbedding(Long documentId);

    /**
     * 批量补偿同步指定来源下尚未完成的文档向量。
     *
     * @param sourceType 文档来源类型
     * @param limit 本次最多处理的文档数量
     * @return 成功同步的文档数量
     */
    int syncUnsyncedDocuments(String sourceType, int limit);
}
