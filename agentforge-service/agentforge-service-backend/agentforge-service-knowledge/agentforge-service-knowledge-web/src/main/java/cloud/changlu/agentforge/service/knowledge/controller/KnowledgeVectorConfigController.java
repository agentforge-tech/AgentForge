package cloud.changlu.agentforge.service.knowledge.controller;

import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeEmbeddingConfig;
import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeMilvusConfig;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeVectorConfigVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeVectorTestVo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 知识库向量化配置 Controller。
 *
 * @author changlu
 * @since 2026-12-27
 */
@RestController
@RequestMapping("/api/knowledge/vector-config")
@CrossOrigin
public class KnowledgeVectorConfigController {

    private final KnowledgeVectorConfigService vectorConfigService;

    public KnowledgeVectorConfigController(KnowledgeVectorConfigService vectorConfigService) {
        this.vectorConfigService = vectorConfigService;
    }

    @GetMapping
    public KnowledgeVectorConfigVo getConfig() {
        KnowledgeVectorConfigVo vo = new KnowledgeVectorConfigVo();
        vo.setEnabled(Boolean.valueOf(vectorConfigService.isEnabled()));
        vo.setMilvusConfig(vectorConfigService.getMilvusConfig());
        KnowledgeEmbeddingConfig config = vectorConfigService.getEmbeddingConfig();
        if (config != null) {
            vo.embeddingConfig = config.withoutSecret();
            vo.hasEmbeddingApiKey = org.springframework.util.StringUtils.hasText(config.apiKey);
        }
        return vo;
    }

    @PostMapping("/enabled")
    public KnowledgeVectorConfigVo setEnabled(@RequestParam("enabled") boolean enabled) {
        vectorConfigService.setEnabled(enabled);
        return getConfig();
    }

    @PostMapping("/milvus")
    public KnowledgeVectorConfigVo saveMilvus(@RequestBody KnowledgeMilvusConfig config) {
        vectorConfigService.saveMilvusConfig(config);
        return getConfig();
    }

    @PostMapping("/embedding")
    public KnowledgeVectorConfigVo saveEmbedding(
            @RequestBody KnowledgeEmbeddingConfig config,
            @RequestParam(value = "clearApiKey", defaultValue = "false") boolean clearApiKey) {
        vectorConfigService.saveEmbeddingConfig(config, clearApiKey);
        return getConfig();
    }

    @PostMapping("/test-milvus")
    public KnowledgeVectorTestVo testMilvus() {
        return vectorConfigService.testMilvus();
    }

    @PostMapping("/test-embedding")
    public KnowledgeVectorTestVo testEmbedding(
            @RequestBody(required = false) KnowledgeEmbeddingConfig config,
            @RequestParam(value = "clearApiKey", defaultValue = "false") boolean clearApiKey) {
        return config == null
                ? vectorConfigService.testEmbedding()
                : vectorConfigService.testEmbedding(config, clearApiKey);
    }
}
