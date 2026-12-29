package cloud.changlu.agentforge.service.knowledge.fake;

import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeDocumentMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeVectorConfigMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueMonitorSyncMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueSyncRecordMapper;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeVectorConfigPojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueSyncRecordPojo;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/** 测试用内存版 Mapper 集合（不依赖数据库），实现 knowledge 模块 DAO 接口的最小行为。 */
public class InMemoryKnowledgeRepositories {

    public final AtomicLong idSeq = new AtomicLong(0L);
    public final Map<Long, KnowledgeBasePojo> bases = new LinkedHashMap<Long, KnowledgeBasePojo>();
    public final Map<Long, KnowledgeDocumentPojo> documents =
            new LinkedHashMap<Long, KnowledgeDocumentPojo>();
    public final Map<Long, KnowledgeYuqueSyncRecordPojo> records =
            new LinkedHashMap<Long, KnowledgeYuqueSyncRecordPojo>();
    public final Map<Long, KnowledgeYuqueMonitorSyncPojo> monitors =
            new LinkedHashMap<Long, KnowledgeYuqueMonitorSyncPojo>();
    public final Map<String, KnowledgeVectorConfigPojo> vectorConfigs =
            new LinkedHashMap<String, KnowledgeVectorConfigPojo>();
    public final Map<Long, KnowledgeYuqueBasePojo> yuqueBases =
            new LinkedHashMap<Long, KnowledgeYuqueBasePojo>();

    public KnowledgeBaseMapper baseMapper() {
        return new KnowledgeBaseMapper() {
            @Override
            public KnowledgeBasePojo selectById(Long id) {
                return bases.get(id);
            }

            @Override
            public KnowledgeBasePojo selectBySlug(String slug) {
                for (KnowledgeBasePojo pojo : bases.values()) {
                    if (slug != null && slug.equals(pojo.getSlug())) return pojo;
                }
                return null;
            }

            @Override
            public List<KnowledgeBasePojo> selectByIds(List<Long> ids) {
                List<KnowledgeBasePojo> list = new ArrayList<KnowledgeBasePojo>();
                for (Long id : ids) if (bases.containsKey(id)) list.add(bases.get(id));
                return list;
            }

            @Override
            public List<KnowledgeBasePojo> selectList(KnowledgeBasePojo query) {
                List<KnowledgeBasePojo> list = new ArrayList<KnowledgeBasePojo>();
                for (KnowledgeBasePojo pojo : bases.values()) {
                    if (query != null) {
                        if (query.getCreateUserId() != null
                                && !query.getCreateUserId().equals(pojo.getCreateUserId()))
                            continue;
                        if (query.getType() != null
                                && !query.getType().equalsIgnoreCase(pojo.getType())) continue;
                        if (query.getName() != null && !pojo.getName().contains(query.getName()))
                            continue;
                    }
                    list.add(pojo);
                }
                return list;
            }

            @Override
            public List<KnowledgeBasePojo> selectListWithOpen(Long createUserId) {
                List<KnowledgeBasePojo> list = new ArrayList<KnowledgeBasePojo>();
                for (KnowledgeBasePojo pojo : bases.values()) {
                    if (createUserId != null
                            && (createUserId.equals(pojo.getCreateUserId())
                                    || (pojo.getIsPublic() != null && pojo.getIsPublic() == 1))) {
                        list.add(pojo);
                    }
                }
                return list;
            }

            @Override
            public List<KnowledgeBasePojo> selectByTitle(String name) {
                List<KnowledgeBasePojo> list = new ArrayList<KnowledgeBasePojo>();
                for (KnowledgeBasePojo pojo : bases.values())
                    if (pojo.getName().equals(name)) list.add(pojo);
                return list;
            }

            @Override
            public long selectCount(String name, String type, Integer isPublic, Long createUserId) {
                return filterPage(name, type, isPublic, createUserId).size();
            }

            @Override
            public List<KnowledgeBasePojo> selectPage(
                    String name,
                    String type,
                    Integer isPublic,
                    Long createUserId,
                    int start,
                    int pageSize) {
                List<KnowledgeBasePojo> filtered = filterPage(name, type, isPublic, createUserId);
                List<KnowledgeBasePojo> page = new ArrayList<KnowledgeBasePojo>();
                for (int i = start; i < filtered.size() && page.size() < pageSize; i++)
                    page.add(filtered.get(i));
                return page;
            }

            @Override
            public int insert(KnowledgeBasePojo pojo) {
                if (pojo.getId() == null) pojo.setId(idSeq.incrementAndGet());
                bases.put(pojo.getId(), pojo);
                return 1;
            }

            @Override
            public int update(KnowledgeBasePojo pojo) {
                if (pojo.getId() != null && bases.containsKey(pojo.getId())) {
                    bases.put(pojo.getId(), pojo);
                    return 1;
                }
                return 0;
            }

            @Override
            public int deleteById(Long id) {
                return bases.remove(id) == null ? 0 : 1;
            }

            @Override
            public int batchTransfer(List<Long> ids, Long targetUserId, Date modifyTime) {
                int count = 0;
                for (Long id : ids) {
                    KnowledgeBasePojo pojo = bases.get(id);
                    if (pojo != null) {
                        pojo.setCreateUserId(targetUserId);
                        pojo.setModifyTime(modifyTime);
                        count++;
                    }
                }
                return count;
            }

            @Override
            public int updateToc(Long id, String toc, Date modifyTime) {
                KnowledgeBasePojo pojo = bases.get(id);
                if (pojo == null) return 0;
                pojo.setToc(toc);
                pojo.setModifyTime(modifyTime);
                return 1;
            }

            private List<KnowledgeBasePojo> filterPage(
                    String name, String type, Integer isPublic, Long createUserId) {
                List<KnowledgeBasePojo> list = new ArrayList<KnowledgeBasePojo>();
                for (KnowledgeBasePojo pojo : bases.values()) {
                    if (name != null && !name.isEmpty() && !pojo.getName().contains(name)) continue;
                    if (type != null && !type.isEmpty() && !type.equalsIgnoreCase(pojo.getType()))
                        continue;
                    if (isPublic != null && !isPublic.equals(pojo.getIsPublic())) continue;
                    if (createUserId != null
                            && !(createUserId.equals(pojo.getCreateUserId())
                                    || (pojo.getIsPublic() != null && pojo.getIsPublic() == 1)))
                        continue;
                    list.add(pojo);
                }
                return list;
            }
        };
    }

    public KnowledgeDocumentMapper documentMapper() {
        return new KnowledgeDocumentMapper() {
            @Override
            public KnowledgeDocumentPojo selectById(Long id) {
                return documents.get(id);
            }

            @Override
            public List<KnowledgeDocumentPojo> selectByIds(List<Long> ids) {
                List<KnowledgeDocumentPojo> list = new ArrayList<KnowledgeDocumentPojo>();
                for (Long id : ids) if (documents.containsKey(id)) list.add(documents.get(id));
                return list;
            }

            @Override
            public List<KnowledgeDocumentPojo> selectList(KnowledgeDocumentPojo query) {
                List<KnowledgeDocumentPojo> list = new ArrayList<KnowledgeDocumentPojo>();
                for (KnowledgeDocumentPojo doc : documents.values()) {
                    if (query != null) {
                        if (query.getKnowledgeBaseId() != null
                                && !query.getKnowledgeBaseId().equals(doc.getKnowledgeBaseId()))
                            continue;
                        if (query.getUuid() != null && !query.getUuid().equals(doc.getUuid()))
                            continue;
                        if (query.getType() != null
                                && !query.getType().equalsIgnoreCase(doc.getType())) continue;
                        if (query.getBookId() != null && !query.getBookId().equals(doc.getBookId()))
                            continue;
                        if (query.getName() != null && !doc.getName().contains(query.getName()))
                            continue;
                        if (query.getSourceType() != null
                                && !query.getSourceType().equalsIgnoreCase(doc.getSourceType()))
                            continue;
                        if (query.getIsSyncEmbedding() != null
                                && !query.getIsSyncEmbedding().equals(doc.getIsSyncEmbedding()))
                            continue;
                    }
                    list.add(doc);
                }
                return list;
            }

            @Override
            public List<KnowledgeDocumentPojo> selectExportMetadata(Long knowledgeBaseId) {
                return new ArrayList<KnowledgeDocumentPojo>();
            }

            @Override
            public String selectMarkdownContentById(Long id) {
                return documents.get(id) == null ? null : documents.get(id).getMarkdownContent();
            }

            @Override
            public KnowledgeDocumentPojo selectByKnowledgeBaseIdBookIdAndUuid(
                    Long knowledgeBaseId, String bookId, String uuid) {
                for (KnowledgeDocumentPojo doc : documents.values()) {
                    if (knowledgeBaseId != null
                            && knowledgeBaseId.equals(doc.getKnowledgeBaseId())
                            && (bookId == null || bookId.equals(doc.getBookId()))
                            && (uuid == null || uuid.equals(doc.getUuid()))) return doc;
                }
                return null;
            }

            @Override
            public List<KnowledgeDocumentPojo> searchByKeyword(
                    String keyword, Long knowledgeBaseId) {
                List<KnowledgeDocumentPojo> list = new ArrayList<KnowledgeDocumentPojo>();
                for (KnowledgeDocumentPojo doc : documents.values()) {
                    if (knowledgeBaseId != null
                            && !knowledgeBaseId.equals(doc.getKnowledgeBaseId())) continue;
                    boolean match =
                            (doc.getName() != null && doc.getName().contains(keyword))
                                    || (doc.getMarkdownContent() != null
                                            && doc.getMarkdownContent().contains(keyword));
                    if (match) list.add(doc);
                }
                return list;
            }

            @Override
            public Set<String> selectDocumentUuidsByKnowledgeBaseId(
                    Long knowledgeBaseId, String bookId) {
                Set<String> set = new java.util.HashSet<String>();
                for (KnowledgeDocumentPojo doc : documents.values()) {
                    if (knowledgeBaseId != null
                            && !knowledgeBaseId.equals(doc.getKnowledgeBaseId())) continue;
                    if (bookId != null && !bookId.equals(doc.getBookId())) continue;
                    if (doc.getUuid() != null) set.add(doc.getUuid());
                }
                return set;
            }

            @Override
            public List<KnowledgeDocumentPojo> selectUnsyncedDocumentsBySourceType(
                    String sourceType, int limit) {
                List<KnowledgeDocumentPojo> list = new ArrayList<KnowledgeDocumentPojo>();
                for (KnowledgeDocumentPojo doc : documents.values()) {
                    if (sourceType != null
                            && sourceType.equalsIgnoreCase(doc.getSourceType())
                            && "DOC".equalsIgnoreCase(doc.getType())
                            && (doc.getIsSyncEmbedding() == null
                                    || doc.getIsSyncEmbedding() == 0)) {
                        list.add(doc);
                        if (list.size() >= limit) break;
                    }
                }
                return list;
            }

            @Override
            public List<KnowledgeDocumentPojo> selectDocumentDetails(
                    List<String> names, List<Long> ids, Long kbId, Boolean exact) {
                List<KnowledgeDocumentPojo> list = new ArrayList<KnowledgeDocumentPojo>();
                for (KnowledgeDocumentPojo doc : documents.values()) {
                    if (kbId != null && !kbId.equals(doc.getKnowledgeBaseId())) continue;
                    boolean matched = false;
                    if (ids != null && !ids.isEmpty() && ids.contains(doc.getId())) matched = true;
                    if (names != null && !names.isEmpty()) {
                        for (String name : names) {
                            if (Boolean.TRUE.equals(exact)
                                    ? doc.getName().equals(name)
                                    : doc.getName().contains(name)) matched = true;
                        }
                    }
                    if (matched) list.add(doc);
                }
                return list;
            }

            @Override
            public List<KnowledgeDocumentPojo> selectDocumentDetailsByVisitUrl(
                    String visitUrl, Long kbId) {
                List<KnowledgeDocumentPojo> list = new ArrayList<KnowledgeDocumentPojo>();
                for (KnowledgeDocumentPojo doc : documents.values()) {
                    if (kbId != null && !kbId.equals(doc.getKnowledgeBaseId())) continue;
                    if (visitUrl != null
                            && doc.getVisitUrl() != null
                            && doc.getVisitUrl().contains(visitUrl)) list.add(doc);
                }
                return list;
            }

            @Override
            public List<KnowledgeDocumentPojo> selectByParentUuidWithPagination(
                    String parentUuid, Long kbId, Integer pageSize, Integer offset) {
                List<KnowledgeDocumentPojo> siblings = siblings(parentUuid, kbId);
                List<KnowledgeDocumentPojo> page = new ArrayList<KnowledgeDocumentPojo>();
                for (int i = offset; i < siblings.size() && page.size() < pageSize; i++)
                    page.add(siblings.get(i));
                return page;
            }

            @Override
            public int countByParentUuid(String parentUuid, Long kbId) {
                return siblings(parentUuid, kbId).size();
            }

            private List<KnowledgeDocumentPojo> siblings(String parentUuid, Long kbId) {
                List<KnowledgeDocumentPojo> list = new ArrayList<KnowledgeDocumentPojo>();
                for (KnowledgeDocumentPojo doc : documents.values()) {
                    if (kbId != null && !kbId.equals(doc.getKnowledgeBaseId())) continue;
                    if (parentUuid == null || parentUuid.isEmpty()) {
                        if (doc.getParentUuid() == null || doc.getParentUuid().isEmpty())
                            list.add(doc);
                    } else if (parentUuid.equals(doc.getParentUuid())) list.add(doc);
                }
                list.sort(
                        (a, b) ->
                                Integer.compare(
                                        a.getSortOrder() == null ? 0 : a.getSortOrder(),
                                        b.getSortOrder() == null ? 0 : b.getSortOrder()));
                return list;
            }

            @Override
            public int insert(KnowledgeDocumentPojo pojo) {
                if (pojo.getId() == null) pojo.setId(idSeq.incrementAndGet());
                documents.put(pojo.getId(), pojo);
                return 1;
            }

            @Override
            public int update(KnowledgeDocumentPojo pojo) {
                if (pojo.getId() != null && documents.containsKey(pojo.getId())) {
                    documents.put(pojo.getId(), pojo);
                    return 1;
                }
                return 0;
            }

            @Override
            public int deleteById(Long id) {
                return documents.remove(id) == null ? 0 : 1;
            }

            @Override
            public int batchDelete(Long knowledgeBaseId, List<Long> ids) {
                int count = 0;
                for (Long id : ids) {
                    KnowledgeDocumentPojo doc = documents.get(id);
                    if (doc != null
                            && knowledgeBaseId != null
                            && knowledgeBaseId.equals(doc.getKnowledgeBaseId())) {
                        documents.remove(id);
                        count++;
                    }
                }
                return count;
            }

            @Override
            public int updatePosition(
                    Long documentId, Long kbId, String parentUuid, Integer sortOrder) {
                KnowledgeDocumentPojo doc = documents.get(documentId);
                if (doc == null) return 0;
                doc.setParentUuid(parentUuid);
                doc.setSortOrder(sortOrder);
                return 1;
            }

            @Override
            public int markEmbeddingSynced(
                    Long documentId, String name, String markdownContent, String visitUrl) {
                KnowledgeDocumentPojo doc = documents.get(documentId);
                if (doc == null
                        || !java.util.Objects.equals(doc.getName(), name)
                        || !java.util.Objects.equals(doc.getMarkdownContent(), markdownContent)
                        || !java.util.Objects.equals(doc.getVisitUrl(), visitUrl)) return 0;
                doc.setIsSyncEmbedding(1);
                return 1;
            }

            @Override
            public int updateSyncEmbeddingStatus(Long documentId, Integer status) {
                KnowledgeDocumentPojo doc = documents.get(documentId);
                if (doc == null) return 0;
                doc.setIsSyncEmbedding(status);
                return 1;
            }
        };
    }

    public KnowledgeYuqueSyncRecordMapper syncRecordMapper() {
        return new KnowledgeYuqueSyncRecordMapper() {
            @Override
            public KnowledgeYuqueSyncRecordPojo selectById(Long id) {
                return records.get(id);
            }

            @Override
            public int insert(KnowledgeYuqueSyncRecordPojo pojo) {
                if (pojo.getId() == null) pojo.setId(idSeq.incrementAndGet());
                records.put(pojo.getId(), pojo);
                return 1;
            }

            @Override
            public int update(KnowledgeYuqueSyncRecordPojo pojo) {
                if (pojo.getId() != null) records.put(pojo.getId(), pojo);
                return 1;
            }
        };
    }

    public KnowledgeYuqueMonitorSyncMapper monitorMapper() {
        return new KnowledgeYuqueMonitorSyncMapper() {
            @Override
            public KnowledgeYuqueMonitorSyncPojo selectById(Long id) {
                return monitors.get(id);
            }

            @Override
            public List<KnowledgeYuqueMonitorSyncPojo> selectList(
                    KnowledgeYuqueMonitorSyncPojo query) {
                List<KnowledgeYuqueMonitorSyncPojo> list =
                        new ArrayList<KnowledgeYuqueMonitorSyncPojo>();
                for (KnowledgeYuqueMonitorSyncPojo m : monitors.values()) {
                    if (query != null) {
                        if (query.getKnowledgeId() != null
                                && !query.getKnowledgeId().equals(m.getKnowledgeId())) continue;
                        if (query.getMonitorStatus() != null
                                && !query.getMonitorStatus().equals(m.getMonitorStatus())) continue;
                        if (query.getMonitorUuid() != null
                                && !query.getMonitorUuid().equals(m.getMonitorUuid())) continue;
                    }
                    list.add(m);
                }
                return list;
            }

            @Override
            public KnowledgeYuqueMonitorSyncPojo selectByKnowledgeIdAndUuid(
                    Long knowledgeId, String uuid) {
                for (KnowledgeYuqueMonitorSyncPojo m : monitors.values()) {
                    if (java.util.Objects.equals(knowledgeId, m.getKnowledgeId())
                            && java.util.Objects.equals(uuid, m.getMonitorUuid())) return m;
                }
                return null;
            }

            @Override
            public int insert(KnowledgeYuqueMonitorSyncPojo pojo) {
                if (pojo.getId() == null) pojo.setId(idSeq.incrementAndGet());
                monitors.put(pojo.getId(), pojo);
                return 1;
            }

            @Override
            public int update(KnowledgeYuqueMonitorSyncPojo pojo) {
                if (pojo.getId() != null) monitors.put(pojo.getId(), pojo);
                return 1;
            }

            @Override
            public int deleteById(Long id) {
                return monitors.remove(id) == null ? 0 : 1;
            }

            @Override
            public int deleteByKnowledgeId(Long knowledgeId) {
                List<Long> toRemove = new ArrayList<Long>();
                for (KnowledgeYuqueMonitorSyncPojo m : monitors.values()) {
                    if (knowledgeId != null && knowledgeId.equals(m.getKnowledgeId()))
                        toRemove.add(m.getId());
                }
                for (Long id : toRemove) monitors.remove(id);
                return toRemove.size();
            }

            @Override
            public int batchUpdateLastSyncTime(List<Long> ids, Date lastSyncTime) {
                for (Long id : ids) {
                    KnowledgeYuqueMonitorSyncPojo m = monitors.get(id);
                    if (m != null) m.setLastSyncTime(lastSyncTime);
                }
                return ids.size();
            }
        };
    }

    public KnowledgeYuqueBaseMapper yuqueBaseMapper() {
        return new KnowledgeYuqueBaseMapper() {
            @Override
            public KnowledgeYuqueBasePojo selectById(Long id) {
                return yuqueBases.get(id);
            }

            @Override
            public KnowledgeYuqueBasePojo selectByBookId(String bookId) {
                for (KnowledgeYuqueBasePojo pojo : yuqueBases.values())
                    if (java.util.Objects.equals(bookId, pojo.getBookId())) return pojo;
                return null;
            }

            @Override
            public int insert(KnowledgeYuqueBasePojo pojo) {
                if (pojo.getId() == null) pojo.setId(idSeq.incrementAndGet());
                yuqueBases.put(pojo.getId(), pojo);
                return 1;
            }

            @Override
            public int update(KnowledgeYuqueBasePojo pojo) {
                if (pojo.getId() != null) yuqueBases.put(pojo.getId(), pojo);
                return 1;
            }
        };
    }

    public KnowledgeVectorConfigMapper vectorConfigMapper() {
        return new KnowledgeVectorConfigMapper() {
            @Override
            public KnowledgeVectorConfigPojo selectByKey(String key) {
                return vectorConfigs.get(key);
            }

            @Override
            public int insert(KnowledgeVectorConfigPojo pojo) {
                if (pojo.getId() == null) pojo.setId(idSeq.incrementAndGet());
                vectorConfigs.put(pojo.getConfigKey(), pojo);
                return 1;
            }

            @Override
            public int updateByKey(KnowledgeVectorConfigPojo pojo) {
                vectorConfigs.put(pojo.getConfigKey(), pojo);
                return 1;
            }
        };
    }
}
