package cloud.changlu.agentforge.service.knowledge.service.impl;

import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeDocumentMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueMonitorSyncMapper;
import cloud.changlu.agentforge.service.knowledge.domain.enums.KnowledgeEnums;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBasePageQueryReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBaseReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeSyncReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeBasePageVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeDocumentContentDetailVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeInfoVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeOptionVo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeBaseService;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeDocumentIndexer;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.YuqueClient;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.YuQueKnowledgeBaseInfo;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.support.YuqueKnowledgeConfig;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.toc.TreeNode;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.toc.YuqueTreeBuilder;
import cloud.changlu.agentforge.service.knowledge.source.yuque.service.YuqueSyncService;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeConstants;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeDocumentTreeBuilder;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeIdGenerator;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgePageResult;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 通用知识库服务实现：知识库 CRUD、分页、目录树、同步入口、监控管理。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Service
public class KnowledgeBaseServiceImpl implements KnowledgeBaseService {

    private static final Logger LOGGER = LoggerFactory.getLogger(KnowledgeBaseServiceImpl.class);

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final KnowledgeDocumentMapper knowledgeDocumentMapper;
    private final KnowledgeYuqueMonitorSyncMapper monitorSyncMapper;
    private final KnowledgeDocumentServiceImpl knowledgeDocumentService;
    private final YuqueSyncService yuqueSyncService;
    private final YuqueClient yuqueClient;

    // 只缓存远端目录。同步和监控状态每次从本地库重新计算。
    private static class CachedToc {
        final YuQueKnowledgeBaseInfo info;
        final long loadedAt = System.nanoTime();

        CachedToc(YuQueKnowledgeBaseInfo info) {
            this.info = info;
        }
    }

    private final Map<Long, CachedToc> tocCache =
            Collections.synchronizedMap(
                    new LinkedHashMap<Long, CachedToc>(16, 0.75f, true) {
                        @Override
                        protected boolean removeEldestEntry(Map.Entry<Long, CachedToc> eldest) {
                            return size() > 64;
                        }
                    });
    private final KnowledgeDocumentIndexer documentIndexer;
    private final KnowledgeEmbeddingFactory embeddingFactory;

    public KnowledgeBaseServiceImpl(
            KnowledgeBaseMapper knowledgeBaseMapper,
            KnowledgeDocumentMapper knowledgeDocumentMapper,
            KnowledgeYuqueMonitorSyncMapper monitorSyncMapper,
            KnowledgeDocumentServiceImpl knowledgeDocumentService,
            YuqueSyncService yuqueSyncService,
            YuqueClient yuqueClient,
            KnowledgeDocumentIndexer documentIndexer,
            KnowledgeEmbeddingFactory embeddingFactory) {
        this.knowledgeBaseMapper = knowledgeBaseMapper;
        this.knowledgeDocumentMapper = knowledgeDocumentMapper;
        this.monitorSyncMapper = monitorSyncMapper;
        this.knowledgeDocumentService = knowledgeDocumentService;
        this.yuqueSyncService = yuqueSyncService;
        this.yuqueClient = yuqueClient;
        this.documentIndexer = documentIndexer;
        this.embeddingFactory = embeddingFactory;
    }

    @Override
    public KnowledgeBasePojo selectKnowledgeBaseById(Long id) {
        if (id == null) {
            return null;
        }
        return knowledgeBaseMapper.selectById(id);
    }

    @Override
    public List<KnowledgeInfoVo> selectKnowledgeBaseList(Long createUserId) {
        KnowledgeBasePojo query = new KnowledgeBasePojo();
        query.setCreateUserId(createUserId);
        List<KnowledgeBasePojo> pojos = knowledgeBaseMapper.selectList(query);
        if (CollectionUtils.isEmpty(pojos)) {
            return new ArrayList<KnowledgeInfoVo>();
        }
        List<Long> ids = pojos.stream().map(KnowledgeBasePojo::getId).collect(Collectors.toList());
        Map<Long, Integer> countMap =
                knowledgeDocumentService.countDocumentsByKnowledgeBaseIds(ids);
        List<KnowledgeInfoVo> result = new ArrayList<KnowledgeInfoVo>();
        for (KnowledgeBasePojo pojo : pojos) {
            KnowledgeInfoVo vo = toInfoVo(pojo);
            vo.setDocumentCount(countMap.getOrDefault(pojo.getId(), 0));
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<KnowledgeBasePojo> selectKnowledgeBaseList(KnowledgeBasePojo query) {
        return knowledgeBaseMapper.selectList(query == null ? new KnowledgeBasePojo() : query);
    }

    @Override
    public KnowledgeInfoVo getKnowledgeInfo(Long knowledgeBaseId) {
        KnowledgeBasePojo pojo = knowledgeBaseMapper.selectById(knowledgeBaseId);
        if (pojo == null) {
            throw new IllegalArgumentException("知识库不存在: " + knowledgeBaseId);
        }
        KnowledgeInfoVo vo = toInfoVo(pojo);
        vo.setDocumentCount(knowledgeDocumentService.countDocuments(knowledgeBaseId));
        vo.setMonitors(listMonitorSync(knowledgeBaseId));
        return vo;
    }

    @Override
    public KnowledgeInfoVo getKnowledgeInfoBySlug(String slug) {
        if (!StringUtils.hasText(slug)) {
            throw new IllegalArgumentException("slug 不能为空");
        }
        KnowledgeBasePojo pojo = knowledgeBaseMapper.selectBySlug(slug);
        if (pojo == null) {
            throw new IllegalArgumentException("知识库不存在: " + slug);
        }
        KnowledgeInfoVo vo = toInfoVo(pojo);
        vo.setDocumentCount(knowledgeDocumentService.countDocuments(pojo.getId()));
        return vo;
    }

    private KnowledgeInfoVo toInfoVo(KnowledgeBasePojo pojo) {
        KnowledgeInfoVo vo = KnowledgeInfoVo.from(pojo);
        vo.setSourceConfig(null);
        if (KnowledgeEnums.KnowledgeBaseType.YUQUE.getCode().equalsIgnoreCase(pojo.getType())) {
            try {
                YuqueKnowledgeConfig config = YuqueKnowledgeConfig.fromJson(pojo.getSourceConfig());
                if (config != null) {
                    vo.setSourceConfig(config.toMaskedJson());
                }
            } catch (Exception e) {
                LOGGER.warn("语雀配置脱敏失败, knowledgeBaseId={}", pojo.getId(), e);
            }
        }
        return vo;
    }

    @Override
    public boolean isKnowledgeBaseExist(String name) {
        if (!StringUtils.hasText(name)) {
            return false;
        }
        List<KnowledgeBasePojo> existing = knowledgeBaseMapper.selectByTitle(name);
        return !CollectionUtils.isEmpty(existing);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long upsertKnowledgeBase(KnowledgeBaseReq req, Long createUserId) {
        if (req == null || !StringUtils.hasText(req.getTitle())) {
            throw new IllegalArgumentException("知识库名称不能为空");
        }
        String type = req.getType();
        if (KnowledgeEnums.KnowledgeBaseType.getByCode(type) == null) {
            throw new IllegalArgumentException("不支持的知识库类型: " + type);
        }
        String sourceConfig = null;
        if (KnowledgeEnums.KnowledgeBaseType.YUQUE.getCode().equalsIgnoreCase(type)) {
            YuqueKnowledgeConfig config = null;
            if (req.getConfig() != null) {
                String url = req.getConfig().get(KnowledgeConstants.YUQUE_CONFIG_URL);
                String token = req.getConfig().get(KnowledgeConstants.YUQUE_CONFIG_TOKEN);
                if (YuqueKnowledgeConfig.isMaskedToken(token)) {
                    if (req.getId() == null) throw new IllegalArgumentException("请输入有效的语雀 Token");
                    // 掩码 token 沿用旧配置
                    if (req.getId() != null) {
                        KnowledgeBasePojo existing = knowledgeBaseMapper.selectById(req.getId());
                        if (existing != null) {
                            YuqueKnowledgeConfig old =
                                    YuqueKnowledgeConfig.fromJson(existing.getSourceConfig());
                            if (old != null) {
                                if (!old.getUrl().equals(url))
                                    throw new IllegalArgumentException("修改语雀地址后请重新输入 Token");
                                token = old.getToken();
                            }
                        }
                    }
                }
                config = YuqueKnowledgeConfig.of(url, token);
            }
            if (config == null) {
                throw new IllegalArgumentException("语雀知识库配置不能为空");
            }
            sourceConfig = config.toJson();
        }
        Date now = new Date();
        Long targetKnowledgeId = req.getId();
        if (targetKnowledgeId != null) {
            KnowledgeBasePojo existing = knowledgeBaseMapper.selectById(targetKnowledgeId);
            if (existing == null) {
                throw new IllegalArgumentException("知识库不存在: " + targetKnowledgeId);
            }
            existing.setName(req.getTitle().trim());
            existing.setDescription(req.getDescription());
            existing.setType(type);
            if (sourceConfig != null) {
                existing.setSourceConfig(sourceConfig);
            }
            existing.setIsPublic(
                    req.getIsPublic() == null ? existing.getIsPublic() : req.getIsPublic());
            existing.setModifyTime(now);
            knowledgeBaseMapper.update(existing);
            tocCache.remove(existing.getId());
            return existing.getId();
        }
        if (isKnowledgeBaseExist(req.getTitle().trim())) {
            throw new IllegalArgumentException("同名知识库已存在: " + req.getTitle());
        }
        KnowledgeBasePojo pojo = new KnowledgeBasePojo();
        pojo.setName(req.getTitle().trim());
        pojo.setSlug(KnowledgeIdGenerator.nextId());
        pojo.setDescription(req.getDescription());
        pojo.setType(type);
        pojo.setSourceConfig(sourceConfig);
        pojo.setIsPublic(req.getIsPublic() == null ? 0 : req.getIsPublic());
        pojo.setCreateUserId(
                createUserId == null ? KnowledgeConstants.DEFAULT_USER_ID : createUserId);
        pojo.setCollectionName(
                String.format(
                        "knowledge_%s_%s", type.toLowerCase(), KnowledgeIdGenerator.nextId()));
        pojo.setCreateTime(now);
        pojo.setModifyTime(now);
        knowledgeBaseMapper.insert(pojo);
        return pojo.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteKnowledgeBaseById(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("知识库ID不能为空");
        }
        KnowledgeBasePojo pojo = knowledgeBaseMapper.selectById(id);
        if (pojo == null) {
            throw new IllegalArgumentException("知识库不存在: " + id);
        }
        // 删除关联文档与监控
        knowledgeDocumentService.deleteAllDocuments(id);
        monitorSyncMapper.deleteByKnowledgeId(id);
        // 删除向量集合
        if (StringUtils.hasText(pojo.getCollectionName())) {
            try {
                embeddingFactory
                        .getVectorStore(pojo.getCollectionName())
                        .dropCollection(pojo.getCollectionName());
            } catch (Exception e) {
                LOGGER.warn("删除知识库向量集合失败: {}", pojo.getCollectionName(), e);
            }
        }
        tocCache.remove(id);
        return knowledgeBaseMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int batchTransferKnowledgeBase(
            List<Long> knowledgeBaseIds, Long targetUserId, Long currentUserId) {
        if (CollectionUtils.isEmpty(knowledgeBaseIds)) {
            throw new IllegalArgumentException("知识库ID列表不能为空");
        }
        if (targetUserId == null) {
            throw new IllegalArgumentException("目标用户ID不能为空");
        }
        if (currentUserId == null) {
            throw new IllegalArgumentException("当前用户ID不能为空");
        }
        if (targetUserId.equals(currentUserId)) {
            throw new IllegalArgumentException("不能将知识库转让给自己");
        }
        List<Long> notOwned = new ArrayList<Long>();
        for (Long id : knowledgeBaseIds) {
            KnowledgeBasePojo pojo = knowledgeBaseMapper.selectById(id);
            if (pojo == null) {
                throw new IllegalArgumentException("知识库不存在，ID: " + id);
            }
            if (!currentUserId.equals(pojo.getCreateUserId())) {
                notOwned.add(id);
            }
        }
        if (!notOwned.isEmpty()) {
            throw new IllegalArgumentException("只能转让自己创建的知识库，以下知识库不属于您: " + notOwned);
        }
        return knowledgeBaseMapper.batchTransfer(knowledgeBaseIds, targetUserId, new Date());
    }

    @Override
    public int batchDeleteDocuments(Long knowledgeBaseId, List<Long> documentIds) {
        return knowledgeDocumentService.batchDeleteDocuments(knowledgeBaseId, documentIds);
    }

    @Override
    public KnowledgePageResult<List<KnowledgeBasePageVo>> queryKnowledgeBasePage(
            KnowledgeBasePageQueryReq req, Long currentUserId) {
        KnowledgeBasePageQueryReq query = req == null ? new KnowledgeBasePageQueryReq() : req;
        int currentPage =
                query.getCurrentPage() == null || query.getCurrentPage() < 1
                        ? 1
                        : query.getCurrentPage();
        int pageSize =
                query.getPageSize() == null || query.getPageSize() < 1
                        ? 10
                        : Math.min(query.getPageSize(), 100);
        int start = (currentPage - 1) * pageSize;
        long total =
                knowledgeBaseMapper.selectCount(
                        query.getName(), query.getType(), query.getIsPublic(), currentUserId);
        if (total == 0) {
            return new KnowledgePageResult<List<KnowledgeBasePageVo>>(
                    currentPage, pageSize, 0L, new ArrayList<KnowledgeBasePageVo>());
        }
        List<KnowledgeBasePojo> pojos =
                knowledgeBaseMapper.selectPage(
                        query.getName(),
                        query.getType(),
                        query.getIsPublic(),
                        currentUserId,
                        start,
                        pageSize);
        List<KnowledgeBasePageVo> result = new ArrayList<KnowledgeBasePageVo>();
        for (KnowledgeBasePojo pojo : pojos) {
            KnowledgeBasePageVo vo = new KnowledgeBasePageVo();
            vo.setId(pojo.getId());
            vo.setName(pojo.getName());
            vo.setDescription(pojo.getDescription());
            vo.setType(pojo.getType());
            vo.setDocumentCount(knowledgeDocumentService.countDocuments(pojo.getId()));
            vo.setIsPublic(pojo.getIsPublic());
            vo.setCollectionName(pojo.getCollectionName());
            vo.setCreateUserId(pojo.getCreateUserId());
            vo.setCreateTime(pojo.getCreateTime());
            vo.setModifyTime(pojo.getModifyTime());
            if (KnowledgeEnums.KnowledgeBaseType.YUQUE.getCode().equalsIgnoreCase(pojo.getType())) {
                try {
                    YuqueKnowledgeConfig config =
                            YuqueKnowledgeConfig.fromJson(pojo.getSourceConfig());
                    if (config != null) {
                        vo.setSourceConfig(config.toMaskedJson());
                    }
                } catch (Exception e) {
                    vo.setSourceConfig(null);
                }
            } else {
                vo.setSourceConfig(pojo.getSourceConfig());
            }
            result.add(vo);
        }
        return new KnowledgePageResult<List<KnowledgeBasePageVo>>(
                currentPage, pageSize, total, result);
    }

    @Override
    public List<KnowledgeOptionVo<Long>> getKnowledgeBaseOptions(Long createUserId) {
        List<KnowledgeBasePojo> pojos = knowledgeBaseMapper.selectListWithOpen(createUserId);
        if (CollectionUtils.isEmpty(pojos)) {
            return new ArrayList<KnowledgeOptionVo<Long>>();
        }
        List<KnowledgeBasePojo> mine = new ArrayList<KnowledgeBasePojo>();
        List<KnowledgeBasePojo> publicList = new ArrayList<KnowledgeBasePojo>();
        for (KnowledgeBasePojo pojo : pojos) {
            if (createUserId != null && createUserId.equals(pojo.getCreateUserId())) {
                mine.add(pojo);
            } else {
                publicList.add(pojo);
            }
        }
        List<KnowledgeOptionVo<Long>> options = new ArrayList<KnowledgeOptionVo<Long>>();
        for (KnowledgeBasePojo pojo : mine) {
            options.add(new KnowledgeOptionVo<Long>(buildOptionLabel(pojo, false), pojo.getId()));
        }
        for (KnowledgeBasePojo pojo : publicList) {
            options.add(new KnowledgeOptionVo<Long>(buildOptionLabel(pojo, true), pojo.getId()));
        }
        return options;
    }

    private String buildOptionLabel(KnowledgeBasePojo pojo, boolean isPublic) {
        KnowledgeEnums.KnowledgeBaseType type =
                KnowledgeEnums.KnowledgeBaseType.getByCode(pojo.getType());
        String typeName = type == null ? pojo.getType() : type.getDesc();
        String label = pojo.getName() + "-" + typeName;
        return isPublic ? label + "-公开" : label;
    }

    @Override
    public List<DocumentTreeNodeVo> getKnowledgeBaseTree(Long knowledgeBaseId) {
        KnowledgeBasePojo pojo = knowledgeBaseMapper.selectById(knowledgeBaseId);
        if (pojo == null) {
            throw new IllegalArgumentException("知识库不存在: " + knowledgeBaseId);
        }
        List<DocumentTreeNodeVo> roots =
                knowledgeDocumentService.buildDocumentTree(knowledgeBaseId);
        KnowledgeDocumentTreeBuilder.sortNodes(roots);
        return roots;
    }

    @Override
    public List<DocumentTreeNodeVo> getYuQueKnowledgeTree(Long knowledgeBaseId, boolean isForce) {
        KnowledgeBasePojo pojo = knowledgeBaseMapper.selectById(knowledgeBaseId);
        if (pojo == null) {
            throw new IllegalArgumentException("知识库不存在: " + knowledgeBaseId);
        }
        if (!KnowledgeEnums.KnowledgeBaseType.YUQUE.getCode().equalsIgnoreCase(pojo.getType())) {
            throw new IllegalArgumentException("当前知识库不是语雀知识库: " + knowledgeBaseId);
        }
        YuqueKnowledgeConfig config = YuqueKnowledgeConfig.fromJson(pojo.getSourceConfig());
        if (config == null) {
            throw new IllegalArgumentException("语雀知识库配置缺失");
        }
        if (isForce) tocCache.remove(knowledgeBaseId);
        CachedToc toc = tocCache.get(knowledgeBaseId);
        if (toc == null || System.nanoTime() - toc.loadedAt >= TimeUnit.MINUTES.toNanos(5)) {
            toc =
                    new CachedToc(
                            yuqueClient.getKnowledgeBaseInfo(config.getUrl(), config.getToken()));
            tocCache.put(knowledgeBaseId, toc);
        }
        List<TreeNode> treeNodes =
                YuqueTreeBuilder.buildKnowledgeTree(toc.info.getTocList(), config.getUrl());

        Set<String> syncedUuids = new HashSet<String>();
        KnowledgeDocumentPojo query = new KnowledgeDocumentPojo();
        query.setKnowledgeBaseId(knowledgeBaseId);
        List<KnowledgeDocumentPojo> documents = knowledgeDocumentMapper.selectList(query);
        if (!CollectionUtils.isEmpty(documents)) {
            for (KnowledgeDocumentPojo doc : documents) {
                if (doc.getUuid() != null) {
                    syncedUuids.add(doc.getUuid());
                }
            }
        }
        return convertYuqueTree(treeNodes, syncedUuids);
    }

    private List<DocumentTreeNodeVo> convertYuqueTree(
            List<TreeNode> treeNodes, Set<String> syncedUuids) {
        List<DocumentTreeNodeVo> result = new ArrayList<DocumentTreeNodeVo>();
        if (CollectionUtils.isEmpty(treeNodes)) {
            return result;
        }
        for (TreeNode node : treeNodes) {
            result.add(convertYuqueNode(node, syncedUuids));
        }
        return result;
    }

    private DocumentTreeNodeVo convertYuqueNode(TreeNode node, Set<String> syncedUuids) {
        DocumentTreeNodeVo vo =
                new DocumentTreeNodeVo(
                        -1L,
                        node.getUuid(),
                        node.getTitle(),
                        node.getType(),
                        node.getParent_uuid());
        vo.setJumpUrl(node.getJumpUrl());
        vo.setSynced(syncedUuids.contains(node.getUuid()));
        if (node.getChildren() != null && !node.getChildren().isEmpty()) {
            List<DocumentTreeNodeVo> children = new ArrayList<DocumentTreeNodeVo>();
            for (TreeNode child : node.getChildren()) {
                children.add(convertYuqueNode(child, syncedUuids));
            }
            vo.setChildren(children);
        }
        return vo;
    }

    @Override
    public Long startAsyncSync(KnowledgeSyncReq req) {
        if (req == null || req.getTargetKnowledgeId() == null) {
            throw new IllegalArgumentException("targetKnowledgeId 不能为空");
        }
        KnowledgeBasePojo pojo = knowledgeBaseMapper.selectById(req.getTargetKnowledgeId());
        if (pojo == null) {
            throw new IllegalArgumentException("知识库不存在: " + req.getTargetKnowledgeId());
        }
        if (!KnowledgeEnums.KnowledgeBaseType.YUQUE.getCode().equalsIgnoreCase(pojo.getType())) {
            return 0L;
        }
        String syncType = req.getSyncType();
        KnowledgeEnums.SyncType type = KnowledgeEnums.SyncType.getByCode(syncType);
        if (type == null) {
            return 0L;
        }
        switch (type) {
            case DIRECTORY:
                return yuqueSyncService.startAsyncDirectorySync(
                        req.getTargetKnowledgeId(), extractDirectoryUuid(req.getSyncConfig()));
            case DOCUMENT:
                return yuqueSyncService.startAsyncDocumentSync(
                        req.getTargetKnowledgeId(), extractDocumentUuids(req.getSyncConfig()));
            case FULL:
            default:
                return yuqueSyncService.startAsyncFullSync(req.getTargetKnowledgeId());
        }
    }

    private String extractDirectoryUuid(Map<String, Object> syncConfig) {
        if (syncConfig == null) {
            return "";
        }
        Object uuids = syncConfig.get(KnowledgeConstants.YUQUE_CONFIG_UUIDS);
        if (uuids instanceof List && !((List<?>) uuids).isEmpty()) {
            return String.valueOf(((List<?>) uuids).get(0));
        }
        Object uuid = syncConfig.get("uuid");
        return uuid == null ? "" : String.valueOf(uuid);
    }

    private List<String> extractDocumentUuids(Map<String, Object> syncConfig) {
        List<String> result = new ArrayList<String>();
        if (syncConfig == null) {
            return result;
        }
        Object uuids = syncConfig.get(KnowledgeConstants.YUQUE_CONFIG_UUIDS);
        if (uuids instanceof List) {
            for (Object item : (List<?>) uuids) {
                if (item != null) {
                    result.add(String.valueOf(item));
                }
            }
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<KnowledgeYuqueMonitorSyncPojo> addMonitorSync(
            Long knowledgeBaseId, List<String> uuids) {
        if (CollectionUtils.isEmpty(uuids)) {
            throw new IllegalArgumentException("监控UUID列表不能为空");
        }
        if (knowledgeBaseId == null) {
            throw new IllegalArgumentException("knowledgeBaseId 不能为空");
        }
        List<KnowledgeYuqueMonitorSyncPojo> result = new ArrayList<KnowledgeYuqueMonitorSyncPojo>();
        Date now = new Date();
        for (String uuid : uuids) {
            if (!StringUtils.hasText(uuid)) {
                continue;
            }
            KnowledgeYuqueMonitorSyncPojo existing =
                    monitorSyncMapper.selectByKnowledgeIdAndUuid(knowledgeBaseId, uuid);
            if (existing != null) {
                result.add(existing);
                continue;
            }
            KnowledgeYuqueMonitorSyncPojo monitor = new KnowledgeYuqueMonitorSyncPojo();
            monitor.setKnowledgeId(knowledgeBaseId);
            monitor.setMonitorUuid(uuid);
            monitor.setMonitorDirctionName(String.format("自动监控-%s-%s", knowledgeBaseId, uuid));
            monitor.setMonitorStatus(KnowledgeEnums.MonitorStatus.ENABLED.getCode());
            monitor.setCreateTime(now);
            monitor.setModifyTime(now);
            monitorSyncMapper.insert(monitor);
            result.add(monitor);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int removeMonitorSync(Long knowledgeBaseId, String uuid) {
        if (knowledgeBaseId == null || !StringUtils.hasText(uuid)) {
            throw new IllegalArgumentException("知识库ID和监控UUID不能为空");
        }
        KnowledgeYuqueMonitorSyncPojo existing =
                monitorSyncMapper.selectByKnowledgeIdAndUuid(knowledgeBaseId, uuid);
        if (existing == null) {
            throw new IllegalArgumentException("未找到对应的监控记录");
        }
        return monitorSyncMapper.deleteById(existing.getId());
    }

    @Override
    public List<KnowledgeYuqueMonitorSyncPojo> listMonitorSync(Long knowledgeBaseId) {
        if (knowledgeBaseId == null) {
            return new ArrayList<KnowledgeYuqueMonitorSyncPojo>();
        }
        KnowledgeYuqueMonitorSyncPojo query = new KnowledgeYuqueMonitorSyncPojo();
        query.setKnowledgeId(knowledgeBaseId);
        List<KnowledgeYuqueMonitorSyncPojo> monitors = monitorSyncMapper.selectList(query);
        return monitors == null ? new ArrayList<KnowledgeYuqueMonitorSyncPojo>() : monitors;
    }

    @Override
    public void monitorYuqueKnowledgeSync(
            Long knowledgeBaseId,
            List<String> uuids,
            List<KnowledgeYuqueMonitorSyncPojo> monitors) {
        yuqueSyncService.monitorYuqueKnowledgeSync(knowledgeBaseId, uuids, monitors);
    }

    @Override
    public String getCombinedMarkdownContent(Long knowledgeBaseId, List<Long> documentIds) {
        return knowledgeDocumentService.getCombinedMarkdownContent(knowledgeBaseId, documentIds);
    }

    @Override
    public KnowledgeDocumentContentDetailVo getDocumentContentDetail(
            Long knowledgeBaseId, List<Long> documentIds) {
        return knowledgeDocumentService.getDocumentContentDetail(knowledgeBaseId, documentIds);
    }

    @Override
    public Map<Long, Integer> getDocumentCountMap(List<Long> knowledgeBaseIds) {
        return knowledgeDocumentService.countDocumentsByKnowledgeBaseIds(knowledgeBaseIds);
    }
}
