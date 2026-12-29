package cloud.changlu.agentforge.service.knowledge.controller;

import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentAddDirReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentAddDocReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentDeleteReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentMoveReq;
import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentUpdateReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentDetailVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentSearchVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;
import cloud.changlu.agentforge.service.knowledge.service.impl.CustomKnowledgeDocumentServiceImpl;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 自定义知识库文档 Controller。
 *
 * @author changlu
 * @since 2026-12-27
 */
@RestController
@RequestMapping("/api/knowledge/custom/document")
@CrossOrigin
public class KnowledgeCustomDocumentController {

    private final CustomKnowledgeDocumentServiceImpl customDocumentService;

    public KnowledgeCustomDocumentController(
            CustomKnowledgeDocumentServiceImpl customDocumentService) {
        this.customDocumentService = customDocumentService;
    }

    @GetMapping("/tree/{knowledgeBaseId}")
    public List<DocumentTreeNodeVo> tree(@PathVariable("knowledgeBaseId") Long knowledgeBaseId) {
        return customDocumentService.getDocumentTree(knowledgeBaseId);
    }

    @PostMapping("/addDir")
    public CustomKnowledgeDocumentDetailVo addDir(
            @RequestBody CustomKnowledgeDocumentAddDirReq request) {
        return customDocumentService.addDirectory(request);
    }

    @PostMapping("/addDoc")
    public CustomKnowledgeDocumentDetailVo addDoc(
            @RequestBody CustomKnowledgeDocumentAddDocReq request) {
        return customDocumentService.addDocument(request);
    }

    @PostMapping("/update")
    public CustomKnowledgeDocumentDetailVo update(
            @RequestBody CustomKnowledgeDocumentUpdateReq request) {
        return customDocumentService.updateDocument(request);
    }

    @PostMapping("/move")
    public CustomKnowledgeDocumentDetailVo move(
            @RequestBody CustomKnowledgeDocumentMoveReq request) {
        return customDocumentService.moveDocument(request);
    }

    @GetMapping("/detail/{documentId}")
    public CustomKnowledgeDocumentDetailVo detail(
            @PathVariable("documentId") Long documentId,
            @RequestParam("knowledgeBaseId") Long knowledgeBaseId) {
        return customDocumentService.getDocumentDetail(knowledgeBaseId, documentId);
    }

    @GetMapping("/search")
    public List<CustomKnowledgeDocumentSearchVo> search(
            @RequestParam("knowledgeBaseId") Long knowledgeBaseId,
            @RequestParam("keyword") String keyword,
            @RequestParam(value = "limit", defaultValue = "20") Integer limit) {
        return customDocumentService.searchDocuments(knowledgeBaseId, keyword, limit);
    }

    @PostMapping("/delete")
    public Integer delete(@RequestBody CustomKnowledgeDocumentDeleteReq request) {
        return Integer.valueOf(customDocumentService.deleteDocument(request));
    }
}
