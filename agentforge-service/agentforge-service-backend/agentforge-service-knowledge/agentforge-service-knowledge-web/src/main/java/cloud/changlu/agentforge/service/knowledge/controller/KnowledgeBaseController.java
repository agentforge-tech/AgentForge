package cloud.changlu.agentforge.service.knowledge.controller;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;
import cloud.changlu.agentforge.service.knowledge.domain.req.DocumentBatchOperationReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBasePageQueryReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBaseReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeBatchTransferReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeMonitorAddReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeMonitorRemoveReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.KnowledgeSyncReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.YuQueTreeReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeBasePageVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeDocumentContentDetailVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeInfoVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeOptionVo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeBaseService;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgePageResult;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 通用知识库 Controller，接口路径与参考实现保持一致。
 *
 * @author changlu
 * @since 2026-12-27
 */
@RestController
@RequestMapping("/api/knowledge")
@CrossOrigin
public class KnowledgeBaseController {

    private static final long DEFAULT_USER_ID = 1L;

    private final KnowledgeBaseService knowledgeBaseService;

    public KnowledgeBaseController(KnowledgeBaseService knowledgeBaseService) {
        this.knowledgeBaseService = knowledgeBaseService;
    }

    @GetMapping("/list")
    public List<KnowledgeInfoVo> list() {
        return knowledgeBaseService.selectKnowledgeBaseList(DEFAULT_USER_ID);
    }

    @PostMapping("/page")
    public KnowledgePageResult<List<KnowledgeBasePageVo>> page(
            @RequestBody KnowledgeBasePageQueryReq req) {
        return knowledgeBaseService.queryKnowledgeBasePage(req, DEFAULT_USER_ID);
    }

    @PostMapping("/upsert")
    public Long upsert(@RequestBody KnowledgeBaseReq req) {
        return knowledgeBaseService.upsertKnowledgeBase(req, DEFAULT_USER_ID);
    }

    @PostMapping("/batchTransfer")
    public String batchTransfer(@RequestBody KnowledgeBatchTransferReq req) {
        knowledgeBaseService.batchTransferKnowledgeBase(
                req.getKnowledgeBaseIds(), req.getTargetUserId(), DEFAULT_USER_ID);
        return "转让成功！";
    }

    @GetMapping("/info/{knowledgeBaseId}")
    public KnowledgeInfoVo getInfo(@PathVariable("knowledgeBaseId") Long knowledgeBaseId) {
        return knowledgeBaseService.getKnowledgeInfo(knowledgeBaseId);
    }

    @GetMapping("/info/slug/{slug}")
    public KnowledgeInfoVo getInfoBySlug(@PathVariable("slug") String slug) {
        return knowledgeBaseService.getKnowledgeInfoBySlug(slug);
    }

    @GetMapping("/name/available")
    public Boolean checkNameAvailable(@RequestParam("name") String name) {
        String normalizedName = name == null ? "" : name.trim();
        if (normalizedName.isEmpty()) {
            return Boolean.FALSE;
        }
        return Boolean.valueOf(!knowledgeBaseService.isKnowledgeBaseExist(normalizedName));
    }

    @GetMapping("/tree/{knowledgeBaseId}")
    public List<DocumentTreeNodeVo> getTree(@PathVariable("knowledgeBaseId") Long knowledgeBaseId) {
        return knowledgeBaseService.getKnowledgeBaseTree(knowledgeBaseId);
    }

    @PostMapping("/yuque/tree")
    public List<DocumentTreeNodeVo> getYuqueTree(@RequestBody YuQueTreeReq request) {
        return knowledgeBaseService.getYuQueKnowledgeTree(
                request.getKnowledgeBaseId(), request.isForce());
    }

    @PostMapping("/sync")
    public Long startAsyncSync(@RequestBody KnowledgeSyncReq req) {
        return knowledgeBaseService.startAsyncSync(req);
    }

    @GetMapping("/options")
    public List<KnowledgeOptionVo<Long>> getOptions() {
        return knowledgeBaseService.getKnowledgeBaseOptions(DEFAULT_USER_ID);
    }

    @DeleteMapping("/{knowledgeBaseId}")
    public Integer delete(@PathVariable("knowledgeBaseId") Long knowledgeBaseId) {
        return Integer.valueOf(knowledgeBaseService.deleteKnowledgeBaseById(knowledgeBaseId));
    }

    @PostMapping("/documents/batchDelete")
    public Integer batchDeleteDocuments(@RequestBody DocumentBatchOperationReq req) {
        return Integer.valueOf(
                knowledgeBaseService.batchDeleteDocuments(
                        req.getKnowledgeBaseId(), req.getDocumentIds()));
    }

    @PostMapping("/monitor/add")
    public List<KnowledgeYuqueMonitorSyncPojo> addMonitor(@RequestBody KnowledgeMonitorAddReq req) {
        return knowledgeBaseService.addMonitorSync(req.getKnowledgeBaseId(), req.getUuids());
    }

    @DeleteMapping("/monitor/remove")
    public Integer removeMonitor(@RequestBody KnowledgeMonitorRemoveReq req) {
        return Integer.valueOf(
                knowledgeBaseService.removeMonitorSync(req.getKnowledgeBaseId(), req.getUuid()));
    }

    @PostMapping("/documents/combineMarkdown")
    public String combineMarkdown(@RequestBody DocumentBatchOperationReq req) {
        return knowledgeBaseService.getCombinedMarkdownContent(
                req.getKnowledgeBaseId(), req.getDocumentIds());
    }

    @PostMapping("/documents/contentDetail")
    public KnowledgeDocumentContentDetailVo contentDetail(
            @RequestBody DocumentBatchOperationReq req) {
        return knowledgeBaseService.getDocumentContentDetail(
                req.getKnowledgeBaseId(), req.getDocumentIds());
    }
}
