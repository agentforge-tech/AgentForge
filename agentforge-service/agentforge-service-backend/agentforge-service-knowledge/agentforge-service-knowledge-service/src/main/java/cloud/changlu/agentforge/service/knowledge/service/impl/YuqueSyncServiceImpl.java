package cloud.changlu.agentforge.service.knowledge.service.impl;

import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeDocumentMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueMonitorSyncMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueSyncRecordMapper;
import cloud.changlu.agentforge.service.knowledge.domain.enums.KnowledgeEnums;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueSyncRecordPojo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeDocumentIndexer;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.yuque.YuqueClient;
import cloud.changlu.agentforge.service.knowledge.yuque.model.ArticleResponse;
import cloud.changlu.agentforge.service.knowledge.yuque.model.RecentUpdatedDoc;
import cloud.changlu.agentforge.service.knowledge.yuque.model.TocItem;
import cloud.changlu.agentforge.service.knowledge.yuque.model.YuQueKnowledgeBaseInfo;
import cloud.changlu.agentforge.service.knowledge.yuque.support.ISO8601DateUtils;
import cloud.changlu.agentforge.service.knowledge.yuque.support.YuqueKnowledgeConfig;
import cloud.changlu.agentforge.service.knowledge.yuque.toc.TreeNode;
import cloud.changlu.agentforge.service.knowledge.yuque.toc.YuqueTreeBuilder;

import com.google.gson.Gson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;

/**
 * 语雀知识库同步服务：全量同步、目录同步、指定文档同步、增量监控同步。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Service
public class YuqueSyncServiceImpl {

    private static final Logger LOGGER = LoggerFactory.getLogger(YuqueSyncServiceImpl.class);

    private static final int DOCUMENT_SYNC_BATCH_SIZE = 5;
    private static final long DOCUMENT_SYNC_SLEEP_MILLIS = 100L;

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final KnowledgeDocumentMapper knowledgeDocumentMapper;
    private final KnowledgeYuqueBaseMapper yuqueBaseMapper;
    private final KnowledgeYuqueSyncRecordMapper syncRecordMapper;
    private final KnowledgeYuqueMonitorSyncMapper monitorSyncMapper;
    private final YuqueClient yuqueClient;
    private final KnowledgeDocumentIndexer documentIndexer;
    private final KnowledgeVectorConfigService vectorConfigService;
    private final Executor knowledgeSyncExecutor;

    public YuqueSyncServiceImpl(
            KnowledgeBaseMapper knowledgeBaseMapper,
            KnowledgeDocumentMapper knowledgeDocumentMapper,
            KnowledgeYuqueBaseMapper yuqueBaseMapper,
            KnowledgeYuqueSyncRecordMapper syncRecordMapper,
            KnowledgeYuqueMonitorSyncMapper monitorSyncMapper,
            YuqueClient yuqueClient,
            KnowledgeDocumentIndexer documentIndexer,
            KnowledgeVectorConfigService vectorConfigService,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
                    Executor knowledgeSyncExecutor) {
        this.knowledgeBaseMapper = knowledgeBaseMapper;
        this.knowledgeDocumentMapper = knowledgeDocumentMapper;
        this.yuqueBaseMapper = yuqueBaseMapper;
        this.syncRecordMapper = syncRecordMapper;
        this.monitorSyncMapper = monitorSyncMapper;
        this.yuqueClient = yuqueClient;
        this.documentIndexer = documentIndexer;
        this.vectorConfigService = vectorConfigService;
        this.knowledgeSyncExecutor = knowledgeSyncExecutor;
    }

    private Executor executor() {
        return knowledgeSyncExecutor != null
                ? knowledgeSyncExecutor
                : new Executor() {
                    @Override
                    public void execute(Runnable command) {
                        new Thread(command, "knowledge-sync-" + System.currentTimeMillis()).start();
                    }
                };
    }

    /** 全量同步（异步），返回同步记录ID。 */
    public Long startAsyncFullSync(Long knowledgeBaseId) {
        KnowledgeBasePojo knowledgeBase = requireYuqueKnowledgeBase(knowledgeBaseId);
        YuqueKnowledgeConfig config = requireYuqueConfig(knowledgeBase);
        YuQueKnowledgeBaseInfo info =
                yuqueClient.getKnowledgeBaseInfo(config.getUrl(), config.getToken());
        List<TocItem> tocList = info.getTocList();
        KnowledgeYuqueSyncRecordPojo record =
                createSyncRecord(
                        KnowledgeEnums.SyncType.FULL.getCode(),
                        String.valueOf(knowledgeBaseId),
                        "",
                        tocList.size());
        submitAsync(knowledgeBase, config, info, record, tocList);
        return record.getId();
    }

    /** 目录同步（异步）。 */
    public Long startAsyncDirectorySync(Long knowledgeBaseId, String uuid) {
        KnowledgeBasePojo knowledgeBase = requireYuqueKnowledgeBase(knowledgeBaseId);
        YuqueKnowledgeConfig config = requireYuqueConfig(knowledgeBase);
        YuQueKnowledgeBaseInfo info =
                yuqueClient.getKnowledgeBaseInfo(config.getUrl(), config.getToken());
        List<TocItem> tocItems =
                collectTocItemsInDirectory(info.getTocList(), config.getUrl(), uuid);
        KnowledgeYuqueSyncRecordPojo record =
                createSyncRecord(
                        KnowledgeEnums.SyncType.DIRECTORY.getCode(),
                        String.valueOf(knowledgeBaseId),
                        uuid == null ? "" : uuid,
                        tocItems.size());
        submitAsync(knowledgeBase, config, info, record, tocItems);
        return record.getId();
    }

    /** 指定文档同步（异步）。 */
    public Long startAsyncDocumentSync(Long knowledgeBaseId, List<String> uuids) {
        if (CollectionUtils.isEmpty(uuids)) {
            throw new IllegalArgumentException("文档 uuid 列表不能为空");
        }
        KnowledgeBasePojo knowledgeBase = requireYuqueKnowledgeBase(knowledgeBaseId);
        YuqueKnowledgeConfig config = requireYuqueConfig(knowledgeBase);
        YuQueKnowledgeBaseInfo info =
                yuqueClient.getKnowledgeBaseInfo(config.getUrl(), config.getToken());
        Set<String> uuidSet = new HashSet<String>(uuids);
        List<TocItem> tocItems = new ArrayList<TocItem>();
        for (TocItem item : info.getTocList()) {
            if (item.getUuid() != null && uuidSet.contains(item.getUuid())) {
                tocItems.add(item);
            }
        }
        KnowledgeYuqueSyncRecordPojo record =
                createSyncRecord(
                        KnowledgeEnums.SyncType.DOCUMENT.getCode(),
                        String.valueOf(knowledgeBaseId),
                        uuids.toString(),
                        tocItems.size());
        submitAsync(knowledgeBase, config, info, record, tocItems);
        return record.getId();
    }

    /** 增量监控同步（同步执行，供定时任务调用）。 */
    public void monitorYuqueKnowledgeSync(
            Long knowledgeBaseId,
            List<String> uuids,
            List<KnowledgeYuqueMonitorSyncPojo> monitors) {
        if (CollectionUtils.isEmpty(uuids)) {
            return;
        }
        KnowledgeBasePojo knowledgeBase = requireYuqueKnowledgeBase(knowledgeBaseId);
        YuqueKnowledgeConfig config = requireYuqueConfig(knowledgeBase);
        YuQueKnowledgeBaseInfo info =
                yuqueClient.getKnowledgeBaseInfo(config.getUrl(), config.getToken());
        List<RecentUpdatedDoc> recentUpdatedDocs =
                yuqueClient.getRecentUpdatedDocs(info.getBookId(), null, config.getToken());
        Date latestLastSyncTime = getLatestLastSyncTime(monitors);

        Set<String> recentUpdatedUrls = new HashSet<String>();
        Date latestUpdateTime = latestLastSyncTime;
        if (!CollectionUtils.isEmpty(recentUpdatedDocs)) {
            for (RecentUpdatedDoc doc : recentUpdatedDocs) {
                try {
                    Date publishedDate =
                            ISO8601DateUtils.parse(
                                    StringUtils.hasText(doc.getPublishedAt())
                                            ? doc.getPublishedAt()
                                            : doc.getContentUpdatedAt());
                    if (latestUpdateTime == null || publishedDate.after(latestUpdateTime)) {
                        latestUpdateTime = publishedDate;
                    }
                    if (latestLastSyncTime == null || publishedDate.after(latestLastSyncTime)) {
                        recentUpdatedUrls.add(doc.getSlug());
                    }
                } catch (Exception e) {
                    LOGGER.warn("解析语雀文档时间失败: {}", doc.getPublishedAt(), e);
                }
            }
        }

        Set<String> needSyncUuids = new LinkedHashSet<String>();
        List<TocItem> needSyncItems = new ArrayList<TocItem>();
        for (String uuid : uuids) {
            if (!StringUtils.hasText(uuid)) {
                continue;
            }
            List<TocItem> tocItemsInDirectory =
                    collectTocItemsInDirectory(info.getTocList(), config.getUrl(), uuid);
            Set<String> currentUuids = new HashSet<String>();
            for (TocItem item : tocItemsInDirectory) {
                if (item.getUuid() != null) {
                    currentUuids.add(item.getUuid());
                }
            }
            // 已删除节点：db 中存在但最新目录中不存在
            List<KnowledgeDocumentPojo> dbDocuments =
                    listDocumentsByBook(knowledgeBaseId, info.getBookId());
            List<Long> deletedIds = new ArrayList<Long>();
            for (KnowledgeDocumentPojo dbDoc : dbDocuments) {
                if (isUnderDirectory(uuid, dbDoc, dbDocuments)
                        && dbDoc.getUuid() != null
                        && !currentUuids.contains(dbDoc.getUuid())) {
                    deletedIds.add(dbDoc.getId());
                }
            }
            if (!deletedIds.isEmpty()) {
                knowledgeDocumentMapper.batchDelete(knowledgeBaseId, deletedIds);
            }
            // 新增节点 + 最近更新节点
            for (TocItem item : tocItemsInDirectory) {
                boolean exists = containsUuid(dbDocuments, item.getUuid());
                boolean updated = recentUpdatedUrls.contains(item.getUrl());
                if ((!exists || updated) && needSyncUuids.add(item.getUuid())) {
                    needSyncItems.add(item);
                }
            }
        }
        if (needSyncItems.isEmpty()) {
            LOGGER.info("语雀增量同步无需要同步的文档, knowledgeBaseId={}", knowledgeBaseId);
            return;
        }
        KnowledgeYuqueSyncRecordPojo record =
                createSyncRecord(
                        KnowledgeEnums.SyncType.YUQUE_DIRECTORY_INCREMENTAL.getCode(),
                        String.valueOf(knowledgeBaseId),
                        uuids.toString(),
                        needSyncItems.size());
        doFullSyncSync(knowledgeBase, config, info, record, needSyncItems);
        if (!CollectionUtils.isEmpty(monitors)) {
            List<Long> monitorIds = new ArrayList<Long>();
            for (KnowledgeYuqueMonitorSyncPojo monitor : monitors) {
                monitorIds.add(monitor.getId());
            }
            monitorSyncMapper.batchUpdateLastSyncTime(
                    monitorIds, latestUpdateTime == null ? new Date() : latestUpdateTime);
        }
    }

    private boolean isUnderDirectory(
            String directoryUuid,
            KnowledgeDocumentPojo document,
            List<KnowledgeDocumentPojo> allDocuments) {
        if (directoryUuid == null || document == null) {
            return false;
        }
        if (directoryUuid.equals(document.getUuid())) {
            return true;
        }
        Map<String, KnowledgeDocumentPojo> byUuid = new HashMap<String, KnowledgeDocumentPojo>();
        for (KnowledgeDocumentPojo doc : allDocuments) {
            if (doc.getUuid() != null) {
                byUuid.put(doc.getUuid(), doc);
            }
        }
        KnowledgeDocumentPojo current = document;
        Set<String> visited = new HashSet<String>();
        while (current != null && StringUtils.hasText(current.getParentUuid())) {
            if (!visited.add(current.getParentUuid())) {
                return false;
            }
            if (directoryUuid.equals(current.getParentUuid())) {
                return true;
            }
            current = byUuid.get(current.getParentUuid());
        }
        return false;
    }

    private boolean containsUuid(List<KnowledgeDocumentPojo> documents, String uuid) {
        if (uuid == null) {
            return false;
        }
        for (KnowledgeDocumentPojo doc : documents) {
            if (uuid.equals(doc.getUuid())) {
                return true;
            }
        }
        return false;
    }

    private List<KnowledgeDocumentPojo> listDocumentsByBook(Long knowledgeBaseId, String bookId) {
        KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
        query.setKnowledgeBaseId(knowledgeBaseId);
        query.setBookId(bookId);
        return knowledgeDocumentMapper.selectList(query);
    }

    private Date getLatestLastSyncTime(List<KnowledgeYuqueMonitorSyncPojo> monitors) {
        if (CollectionUtils.isEmpty(monitors)) {
            return null;
        }
        Date latest = null;
        for (KnowledgeYuqueMonitorSyncPojo monitor : monitors) {
            if (monitor.getLastSyncTime() != null
                    && (latest == null || monitor.getLastSyncTime().after(latest))) {
                latest = monitor.getLastSyncTime();
            }
        }
        return latest;
    }

    private void submitAsync(
            final KnowledgeBasePojo knowledgeBase,
            final YuqueKnowledgeConfig config,
            final YuQueKnowledgeBaseInfo info,
            final KnowledgeYuqueSyncRecordPojo record,
            final List<TocItem> tocItems) {
        executor()
                .execute(
                        new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    doFullSyncSync(knowledgeBase, config, info, record, tocItems);
                                } catch (Exception e) {
                                    LOGGER.error(
                                            "语雀知识库同步失败, knowledgeBaseId={}, recordId={}",
                                            knowledgeBase.getId(),
                                            record.getId(),
                                            e);
                                    completeSyncRecord(record, false, stackTrace(e));
                                }
                            }
                        });
    }

    private void doFullSyncSync(
            KnowledgeBasePojo knowledgeBase,
            YuqueKnowledgeConfig config,
            YuQueKnowledgeBaseInfo info,
            KnowledgeYuqueSyncRecordPojo record,
            List<TocItem> tocItems) {
        int synced = 0;
        try {
            String tocJson =
                    new Gson().toJson(yuqueClient.buildTocTreeNode(tocItems, config.getUrl()));
            knowledgeBase.setToc(tocJson);
            knowledgeBase.setModifyTime(new Date());
            knowledgeBaseMapper.update(knowledgeBase);

            upsertYuqueBase(knowledgeBase, config, info, tocJson);

            for (int i = 0; i < tocItems.size(); i += DOCUMENT_SYNC_BATCH_SIZE) {
                int end = Math.min(i + DOCUMENT_SYNC_BATCH_SIZE, tocItems.size());
                List<TocItem> batch = tocItems.subList(i, end);
                synced += syncDocumentsBatch(knowledgeBase, config, info, batch);
                updateSyncProgress(record, synced);
            }
            completeSyncRecord(record, true, null);
        } catch (Exception e) {
            LOGGER.error("语雀知识库同步执行失败, knowledgeBaseId={}", knowledgeBase.getId(), e);
            completeSyncRecord(record, false, stackTrace(e));
            throw new IllegalStateException("同步语雀知识库失败: " + e.getMessage(), e);
        }
    }

    private void upsertYuqueBase(
            KnowledgeBasePojo knowledgeBase,
            YuqueKnowledgeConfig config,
            YuQueKnowledgeBaseInfo info,
            String tocJson) {
        KnowledgeYuqueBasePojo existing = yuqueBaseMapper.selectByBookId(info.getBookId());
        Date now = new Date();
        if (existing == null) {
            KnowledgeYuqueBasePojo pojo = new KnowledgeYuqueBasePojo();
            pojo.setName(info.getBookName());
            pojo.setBookId(info.getBookId());
            pojo.setUrl(config.getUrl());
            pojo.setToc(tocJson);
            pojo.setCreateTime(now);
            pojo.setModifyTime(now);
            yuqueBaseMapper.insert(pojo);
        } else {
            existing.setName(info.getBookName());
            existing.setUrl(config.getUrl());
            existing.setToc(tocJson);
            existing.setModifyTime(now);
            yuqueBaseMapper.update(existing);
        }
    }

    private int syncDocumentsBatch(
            KnowledgeBasePojo knowledgeBase,
            YuqueKnowledgeConfig config,
            YuQueKnowledgeBaseInfo info,
            List<TocItem> batchItems) {
        int count = 0;
        String host = "https://" + info.getHost();
        String bookId = info.getBookId();
        for (TocItem tocItem : batchItems) {
            try {
                Long existingId =
                        findExistingDocumentId(knowledgeBase.getId(), bookId, tocItem.getUuid());
                String type = tocItem.getType();
                boolean isDoc = KnowledgeEnums.DocumentType.DOC.getCode().equalsIgnoreCase(type);
                boolean isLink = KnowledgeEnums.DocumentType.LINK.getCode().equalsIgnoreCase(type);
                KnowledgeDocumentPojo document = new KnowledgeDocumentPojo();
                if (existingId != null) {
                    document = knowledgeDocumentMapper.selectById(existingId);
                }
                document.setKnowledgeBaseId(knowledgeBase.getId());
                document.setName(tocItem.getTitle());
                document.setUuid(tocItem.getUuid());
                document.setParentUuid(tocItem.getParent_uuid());
                document.setChildUuid(tocItem.getChild_uuid());
                document.setType(type == null ? KnowledgeEnums.DocumentType.DOC.getCode() : type);
                document.setBookId(bookId);
                document.setSourceType(KnowledgeEnums.SourceType.YUQUE.getCode());
                document.setIsSyncEmbedding(KnowledgeEnums.EmbeddingSyncStatus.UNSYNCED.getCode());
                String articleUrl = tocItem.getUrl();
                if (isDoc) {
                    ArticleResponse response =
                            yuqueClient.getDocMarkdown(articleUrl, bookId, host, config.getToken());
                    ArticleResponse.ArticleData data = response.getData();
                    if (data != null) {
                        document.setMarkdownContent(data.getSourcecode());
                        document.setCreatedAt(parseDate(data.getCreatedAt()));
                        document.setContentUpdatedAt(parseDate(data.getContentUpdatedAt()));
                        document.setPublishedAt(parseDate(data.getPublishedAt()));
                        document.setFirstPublishedAt(parseDate(data.getFirstPublishedAt()));
                    }
                    document.setVisitUrl(
                            StringUtils.hasText(articleUrl)
                                    ? host + "/" + info.getNamespace() + "/" + articleUrl
                                    : "");
                } else if (isLink) {
                    document.setVisitUrl(articleUrl == null ? "" : articleUrl);
                } else {
                    document.setVisitUrl("");
                }
                if (existingId == null) {
                    knowledgeDocumentMapper.insert(document);
                } else {
                    knowledgeDocumentMapper.update(document);
                }
                Long docId = document.getId();
                if (isDoc && StringUtils.hasText(document.getMarkdownContent()) && docId != null) {
                    if (vectorConfigService.isEnabled()) {
                        try {
                            documentIndexer.indexDocument(knowledgeBase, document);
                            knowledgeDocumentMapper.markEmbeddingSynced(
                                    docId,
                                    document.getName(),
                                    document.getMarkdownContent(),
                                    document.getVisitUrl());
                        } catch (Exception e) {
                            LOGGER.warn(
                                    "语雀文档向量同步失败, knowledgeBaseId={}, documentId={}",
                                    knowledgeBase.getId(),
                                    docId,
                                    e);
                        }
                    }
                }
                count++;
                if (DOCUMENT_SYNC_SLEEP_MILLIS > 0) {
                    try {
                        Thread.sleep(DOCUMENT_SYNC_SLEEP_MILLIS);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }
            } catch (Exception e) {
                LOGGER.error(
                        "同步语雀文档失败, knowledgeBaseId={}, uuid={}",
                        knowledgeBase.getId(),
                        tocItem.getUuid(),
                        e);
            }
        }
        return count;
    }

    private Long findExistingDocumentId(Long knowledgeBaseId, String bookId, String uuid) {
        KnowledgeDocumentPojo existing =
                knowledgeDocumentMapper.selectByKnowledgeBaseIdBookIdAndUuid(
                        knowledgeBaseId, bookId, uuid);
        return existing == null ? null : existing.getId();
    }

    private Date parseDate(String value) {
        if (!StringUtils.hasText(value)) {
            return new Date();
        }
        try {
            return ISO8601DateUtils.parse(value);
        } catch (Exception e) {
            return new Date();
        }
    }

    private List<TocItem> collectTocItemsInDirectory(
            List<TocItem> allTocItems, String knowledgeBaseUrl, String uuid) {
        List<TreeNode> treeNodes = yuqueClient.buildTocTreeNode(allTocItems, knowledgeBaseUrl);
        TreeNode targetNode = YuqueTreeBuilder.findNodeByUuid(treeNodes, uuid);
        if (targetNode == null) {
            throw new IllegalArgumentException("未找到UUID为" + uuid + "的目录节点");
        }
        List<TreeNode> docsToSync = new ArrayList<TreeNode>();
        YuqueTreeBuilder.collectDocumentNodes(targetNode, docsToSync);
        List<TocItem> result = new ArrayList<TocItem>();
        for (TreeNode node : docsToSync) {
            TocItem item = new TocItem();
            item.setUuid(node.getUuid());
            item.setTitle(node.getTitle());
            item.setUrl(node.getUrl());
            item.setType(node.getType());
            item.setParent_uuid(node.getParent_uuid());
            item.setChild_uuid(node.getChild_uuid());
            result.add(item);
        }
        return result;
    }

    private KnowledgeYuqueSyncRecordPojo createSyncRecord(
            String type, String bookId, String uuid, int totalDocuments) {
        Date now = new Date();
        KnowledgeYuqueSyncRecordPojo record = new KnowledgeYuqueSyncRecordPojo();
        record.setType(type);
        record.setBookId(bookId);
        record.setUuid(uuid);
        record.setStartTime(now);
        record.setTotalDocuments(Integer.valueOf(totalDocuments));
        record.setSyncedDocuments(Integer.valueOf(0));
        record.setElapsedMillis(Long.valueOf(0L));
        record.setStatus(KnowledgeEnums.SyncStatus.RUNNING.getCode());
        record.setCreateTime(now);
        record.setModifyTime(now);
        syncRecordMapper.insert(record);
        return record;
    }

    private void updateSyncProgress(KnowledgeYuqueSyncRecordPojo record, int syncedDocuments) {
        record.setSyncedDocuments(Integer.valueOf(syncedDocuments));
        record.setElapsedMillis(
                Long.valueOf(System.currentTimeMillis() - record.getStartTime().getTime()));
        record.setModifyTime(new Date());
        syncRecordMapper.update(record);
    }

    private void completeSyncRecord(
            KnowledgeYuqueSyncRecordPojo record, boolean success, String exception) {
        Date endTime = new Date();
        record.setEndTime(endTime);
        record.setStatus(
                success
                        ? KnowledgeEnums.SyncStatus.SUCCESS.getCode()
                        : KnowledgeEnums.SyncStatus.FAILED.getCode());
        record.setException(exception);
        record.setElapsedMillis(Long.valueOf(endTime.getTime() - record.getStartTime().getTime()));
        record.setModifyTime(endTime);
        syncRecordMapper.update(record);
    }

    private String stackTrace(Throwable throwable) {
        java.io.StringWriter writer = new java.io.StringWriter();
        throwable.printStackTrace(new java.io.PrintWriter(writer));
        String trace = writer.toString();
        return trace.length() > 4000 ? trace.substring(0, 4000) : trace;
    }

    private KnowledgeBasePojo requireYuqueKnowledgeBase(Long knowledgeBaseId) {
        if (knowledgeBaseId == null) {
            throw new IllegalArgumentException("knowledgeBaseId 不能为空");
        }
        KnowledgeBasePojo knowledgeBase = knowledgeBaseMapper.selectById(knowledgeBaseId);
        if (knowledgeBase == null) {
            throw new IllegalArgumentException("知识库不存在: " + knowledgeBaseId);
        }
        if (!KnowledgeEnums.KnowledgeBaseType.YUQUE
                .getCode()
                .equalsIgnoreCase(knowledgeBase.getType())) {
            throw new IllegalArgumentException("当前知识库不是语雀知识库: " + knowledgeBaseId);
        }
        return knowledgeBase;
    }

    private YuqueKnowledgeConfig requireYuqueConfig(KnowledgeBasePojo knowledgeBase) {
        YuqueKnowledgeConfig config =
                YuqueKnowledgeConfig.fromJson(knowledgeBase.getSourceConfig());
        if (config == null) {
            throw new IllegalArgumentException("语雀知识库配置缺失: " + knowledgeBase.getId());
        }
        return config;
    }
}
