package cloud.changlu.agentforge.service.knowledge.task;

import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 知识库向量配置启动初始化器。
 *
 * <p>Spring Boot 启动完成后检查数据库中的 Milvus 配置：
 *
 * <ul>
 *   <li>数据库不存在配置时，从 application.yml 读取 Milvus 参数并写入持久化配置表；
 *   <li>数据库已存在配置时，以数据库配置为准，不被 application.yml 覆盖；
 *   <li>该初始化只维护 Milvus 连接参数，不会自动开启向量化开关。
 * </ul>
 *
 * @author changlu
 * @since 2026-12-27
 */
@Component
public class KnowledgeVectorConfigInitializer implements ApplicationRunner {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(KnowledgeVectorConfigInitializer.class);

    private final KnowledgeVectorConfigService vectorConfigService;

    public KnowledgeVectorConfigInitializer(KnowledgeVectorConfigService vectorConfigService) {
        this.vectorConfigService = vectorConfigService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            vectorConfigService.initializeFromApplicationConfigIfAbsent();
            LOGGER.info(
                    "Knowledge Milvus configuration initialized; vector support enabled={}",
                    vectorConfigService.isEnabled());
        } catch (Exception e) {
            LOGGER.warn("知识库 Milvus 配置初始化失败（忽略，不影响服务启动）: {}", e.getMessage());
        }
    }
}
