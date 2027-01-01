package cloud.changlu.agentforge.service.knowledge.controller;

import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueSyncRecordMapper;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeBasePojo;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueSyncRecordPojo;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.YuqueClient;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.YuQueKnowledgeBaseInfo;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.support.YuqueKnowledgeConfig;
import cloud.changlu.agentforge.service.knowledge.source.yuque.service.YuqueSyncService;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 语雀同步与查询 Controller。
 *
 * @author changlu
 * @since 2026-12-27
 */
@RestController
@RequestMapping("/api/yuque")
@CrossOrigin
public class YuqueApiController {

    private final KnowledgeBaseMapper bases;
    private final YuqueClient yuqueClient;
    private final YuqueSyncService yuqueSyncService;
    private final KnowledgeYuqueSyncRecordMapper syncRecordMapper;

    public YuqueApiController(
            KnowledgeBaseMapper bases,
            YuqueClient yuqueClient,
            YuqueSyncService yuqueSyncService,
            KnowledgeYuqueSyncRecordMapper syncRecordMapper) {
        this.bases = bases;
        this.yuqueClient = yuqueClient;
        this.yuqueSyncService = yuqueSyncService;
        this.syncRecordMapper = syncRecordMapper;
    }

    /** 查询语雀知识库信息（目录、基础信息）。 */
    @PostMapping("/getKnowledgeBaseInfo")
    public YuQueKnowledgeBaseInfo getKnowledgeBaseInfo(@RequestBody Map<String, String> body) {
        String url = body == null ? null : body.get("url");
        String token = body == null ? null : body.get("token");
        return yuqueClient.getKnowledgeBaseInfo(url, token);
    }

    // 兼容按 URL、Token 提交的语雀任务，绑定已经配置的目标知识库。
    private Long resolveId(Long id, String url, String token) {
        if (id != null) return id;
        if (url == null || token == null || token.trim().isEmpty())
            throw new IllegalArgumentException("请提供知识库 ID 或语雀 URL 和 Token");
        KnowledgeBasePojo query = new KnowledgeBasePojo();
        query.setType("YUQUE");
        for (KnowledgeBasePojo base : bases.selectList(query)) {
            YuqueKnowledgeConfig config = YuqueKnowledgeConfig.fromJson(base.getSourceConfig());
            if (config != null && url.equals(config.getUrl()) && token.equals(config.getToken()))
                return base.getId();
        }
        throw new IllegalArgumentException("没有匹配的语雀知识库，请检查地址和 Token");
    }

    /** 全量同步。 */
    @PostMapping("/fullSync")
    public Map<String, Object> fullSync(
            @RequestParam(value = "knowledgeBaseId", required = false) Long knowledgeBaseId,
            @RequestParam(value = "knowledgeBaseUrl", required = false) String knowledgeBaseUrl,
            @RequestParam(value = "token", required = false) String token) {
        Long recordId =
                yuqueSyncService.startAsyncFullSync(
                        resolveId(knowledgeBaseId, knowledgeBaseUrl, token));
        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("message", "全量同步任务已提交");
        res.put("syncRecordId", String.valueOf(recordId));
        return res;
    }

    /** 目录同步。 */
    @PostMapping("/directorySync")
    public Map<String, Object> directorySync(
            @RequestParam(value = "knowledgeBaseId", required = false) Long knowledgeBaseId,
            @RequestParam(value = "knowledgeBaseUrl", required = false) String knowledgeBaseUrl,
            @RequestParam(value = "token", required = false) String token,
            @RequestParam("uuid") String uuid) {
        Long recordId =
                yuqueSyncService.startAsyncDirectorySync(
                        resolveId(knowledgeBaseId, knowledgeBaseUrl, token), uuid);
        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("message", "目录同步任务已提交");
        res.put("syncRecordId", String.valueOf(recordId));
        return res;
    }

    /** 查询同步进度。 */
    @GetMapping("/syncProgress/{syncRecordId}")
    public Map<String, Object> syncProgress(@PathVariable("syncRecordId") Long syncRecordId) {
        KnowledgeYuqueSyncRecordPojo record = syncRecordMapper.selectById(syncRecordId);
        Map<String, Object> data = new HashMap<String, Object>();
        if (record == null) {
            data.put("status", "NOT_FOUND");
            return data;
        }
        data.put("totalDocuments", record.getTotalDocuments());
        data.put("syncedDocuments", record.getSyncedDocuments());
        data.put("status", record.getStatus());
        data.put("elapsedMillis", record.getElapsedMillis());
        if ("FAILED".equals(record.getStatus())) {
            data.put("errorMsg", record.getException());
        }
        return data;
    }
}
