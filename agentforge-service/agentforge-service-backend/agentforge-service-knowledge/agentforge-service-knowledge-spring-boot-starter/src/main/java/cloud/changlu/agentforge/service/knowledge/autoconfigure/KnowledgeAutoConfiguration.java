package cloud.changlu.agentforge.service.knowledge.autoconfigure;

import cloud.changlu.agentforge.service.knowledge.controller.KnowledgeArchiveController;
import cloud.changlu.agentforge.service.knowledge.controller.KnowledgeAssets;
import cloud.changlu.agentforge.service.knowledge.controller.KnowledgeBaseController;
import cloud.changlu.agentforge.service.knowledge.controller.KnowledgeCustomDocumentController;
import cloud.changlu.agentforge.service.knowledge.controller.KnowledgeVectorConfigController;
import cloud.changlu.agentforge.service.knowledge.controller.YuqueApiController;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeDocumentIndexer;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeBaseServiceImpl;
import cloud.changlu.agentforge.service.knowledge.service.impl.KnowledgeDocumentServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.custom.service.CustomKnowledgeDocumentServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.custom.task.CustomKnowledgeEmbeddingSyncTask;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.YuqueClient;
import cloud.changlu.agentforge.service.knowledge.source.yuque.service.YuqueSyncServiceImpl;
import cloud.changlu.agentforge.service.knowledge.source.yuque.task.YuqueIncrementalSyncTask;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeMilvusEnvironment;
import cloud.changlu.agentforge.service.knowledge.task.KnowledgeVectorConfigInitializer;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 知识库模块 Spring Boot 自动装配。
 *
 * @author changlu
 * @since 2026-12-27
 */
@AutoConfiguration
@EnableScheduling
@MapperScan("cloud.changlu.agentforge.service.knowledge.dao")
@Import({
    KnowledgeVectorConfigService.class,
    KnowledgeEmbeddingFactory.class,
    KnowledgeDocumentIndexer.class,
    KnowledgeDocumentServiceImpl.class,
    CustomKnowledgeDocumentServiceImpl.class,
    YuqueSyncServiceImpl.class,
    KnowledgeBaseServiceImpl.class,
    YuqueClient.class,
    KnowledgeBaseController.class,
    KnowledgeAssets.class,
    KnowledgeArchiveController.class,
    KnowledgeCustomDocumentController.class,
    KnowledgeVectorConfigController.class,
    YuqueApiController.class,
    KnowledgeVectorConfigInitializer.class,
    CustomKnowledgeEmbeddingSyncTask.class,
    YuqueIncrementalSyncTask.class
})
public class KnowledgeAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(name = "knowledgeSyncExecutor")
    public ThreadPoolTaskExecutor knowledgeSyncExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("knowledge-sync-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(64);
        return executor;
    }

    /** 默认 Milvus 环境配置，从 application.yml 读取（首次启动写入持久化配置）。 */
    @Bean
    @ConditionalOnMissingBean
    public KnowledgeMilvusEnvironment knowledgeMilvusEnvironment(Environment environment) {
        return new ApplicationKnowledgeMilvusEnvironment(environment);
    }

    /** 基于 Spring Environment 的 Milvus 环境配置读取实现。 */
    public static class ApplicationKnowledgeMilvusEnvironment
            implements KnowledgeMilvusEnvironment {

        private final Environment environment;

        public ApplicationKnowledgeMilvusEnvironment(Environment environment) {
            this.environment = environment;
        }

        @Override
        public String getMilvusUri() {
            return environment.getProperty("milvus.uri", "");
        }

        @Override
        public String getMilvusDatabaseName() {
            return environment.getProperty("milvus.database-name", "default");
        }

        @Override
        public String getMilvusCollectionName() {
            return environment.getProperty("milvus.collection-name", "agentforge_knowledge");
        }

        @Override
        public Integer getMilvusDimension() {
            return environment.getProperty(
                    "milvus.dimension", Integer.class, Integer.valueOf(1024));
        }

        @Override
        public String getMilvusUsername() {
            return environment.getProperty("milvus.username", "");
        }

        @Override
        public String getMilvusPassword() {
            return environment.getProperty("milvus.password", "");
        }

        @Override
        public boolean isMilvusRetrieveEmbeddingsOnSearch() {
            return environment.getProperty(
                    "milvus.retrieve-embeddings-on-search", Boolean.class, Boolean.FALSE);
        }

        @Override
        public String getMilvusIdFieldName() {
            return environment.getProperty("milvus.id-field-name", "id");
        }

        @Override
        public String getMilvusTextFieldName() {
            return environment.getProperty("milvus.text-field-name", "text");
        }

        @Override
        public String getMilvusMetadataFieldName() {
            return environment.getProperty("milvus.metadata-field-name", "metadata");
        }

        @Override
        public String getMilvusVectorFieldName() {
            return environment.getProperty("milvus.vector-field-name", "vector");
        }
    }
}
