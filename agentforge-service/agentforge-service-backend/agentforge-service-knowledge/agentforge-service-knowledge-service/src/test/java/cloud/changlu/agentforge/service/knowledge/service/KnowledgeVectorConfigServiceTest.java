package cloud.changlu.agentforge.service.knowledge.service;

import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeMilvusConfig;
import cloud.changlu.agentforge.service.knowledge.fake.InMemoryKnowledgeRepositories;
import cloud.changlu.agentforge.service.knowledge.fake.ToggleableVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeConstants;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeMilvusEnvironment;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** {@link KnowledgeVectorConfigService} 校验与持久化行为。 */
public class KnowledgeVectorConfigServiceTest {

    private static KnowledgeMilvusEnvironment env() {
        return new KnowledgeMilvusEnvironment() {
            @Override
            public String getMilvusUri() {
                return "http://127.0.0.1:19530";
            }

            @Override
            public String getMilvusDatabaseName() {
                return "default";
            }

            @Override
            public String getMilvusCollectionName() {
                return "agentforge_knowledge";
            }

            @Override
            public Integer getMilvusDimension() {
                return Integer.valueOf(1024);
            }

            @Override
            public String getMilvusUsername() {
                return "";
            }

            @Override
            public String getMilvusPassword() {
                return "";
            }

            @Override
            public boolean isMilvusRetrieveEmbeddingsOnSearch() {
                return false;
            }

            @Override
            public String getMilvusIdFieldName() {
                return "id";
            }

            @Override
            public String getMilvusTextFieldName() {
                return "text";
            }

            @Override
            public String getMilvusMetadataFieldName() {
                return "metadata";
            }

            @Override
            public String getMilvusVectorFieldName() {
                return "vector";
            }
        };
    }

    @Test
    public void shouldDefaultDisabledAndInitializeConfigFromEnvironment() {
        InMemoryKnowledgeRepositories repos = new InMemoryKnowledgeRepositories();
        KnowledgeVectorConfigService service =
                new KnowledgeVectorConfigService(
                        repos.vectorConfigMapper(),
                        new com.fasterxml.jackson.databind.ObjectMapper(),
                        null,
                        env());
        assertTrue(!service.isEnabled());
        service.initializeFromApplicationConfigIfAbsent();
        KnowledgeMilvusConfig config = service.getMilvusConfig();
        assertNotNull(config);
        assertEquals("http://127.0.0.1:19530", config.getUri());
        assertEquals(Integer.valueOf(1024), config.getDimension());
        // 初始化不开启向量开关
        assertTrue(!service.isEnabled());
        // 再次初始化不覆盖已有配置
        config.setDimension(Integer.valueOf(768));
        service.saveMilvusConfig(config);
        service.initializeFromApplicationConfigIfAbsent();
        assertEquals(Integer.valueOf(768), service.getMilvusConfig().getDimension());
    }

    @Test
    public void shouldEnableFlagAndReadBatchSize() {
        InMemoryKnowledgeRepositories repos = new InMemoryKnowledgeRepositories();
        ToggleableVectorConfigService service = new ToggleableVectorConfigService(repos, false);
        service.setEnabled(true);
        assertNotNull(repos.vectorConfigs.get(KnowledgeConstants.CONFIG_KEY_VECTOR_ENABLED));
        assertEquals(10, service.getEmbeddingBatchSize());
    }

    @Test
    public void shouldValidateMilvusConfig() {
        InMemoryKnowledgeRepositories repos = new InMemoryKnowledgeRepositories();
        KnowledgeVectorConfigService service =
                new KnowledgeVectorConfigService(
                        repos.vectorConfigMapper(),
                        new com.fasterxml.jackson.databind.ObjectMapper(),
                        null,
                        env());
        try {
            service.validateMilvusConfig(new KnowledgeMilvusConfig());
            fail("空配置应校验失败");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("Milvus"));
        }
        KnowledgeMilvusConfig config = new KnowledgeMilvusConfig();
        config.setUri("http://x");
        config.setDatabaseName("default");
        config.setCollectionName("c");
        config.setDimension(Integer.valueOf(8));
        config.setEmbeddingBatchSize(
                Integer.valueOf(KnowledgeConstants.MAX_EMBEDDING_BATCH_SIZE + 1));
        try {
            service.validateMilvusConfig(config);
            fail("批次大小越界应校验失败");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("批次大小"));
        }
        config.setEmbeddingBatchSize(Integer.valueOf(5));
        service.validateMilvusConfig(config);
    }
}
