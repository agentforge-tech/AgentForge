package cloud.changlu.agentforge.service.knowledge.fake;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeVectorConfigPojo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeMilvusEnvironment;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Date;

/** 测试用向量配置服务：开关直接由构造参数控制。 */
public class ToggleableVectorConfigService extends KnowledgeVectorConfigService {

    private final boolean enabled;
    private final InMemoryKnowledgeRepositories repos;

    public ToggleableVectorConfigService(InMemoryKnowledgeRepositories repos, boolean enabled) {
        super(repos.vectorConfigMapper(), new ObjectMapper(), null, new DefaultEnvironment());
        this.enabled = enabled;
        this.repos = repos;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public int getEmbeddingBatchSize() {
        return 10;
    }

    @Override
    public void setEnabled(boolean enabled) {
        KnowledgeVectorConfigPojo pojo = new KnowledgeVectorConfigPojo();
        pojo.setConfigKey("knowledge_vector_enabled");
        pojo.setConfigValue(Boolean.toString(enabled));
        pojo.setCreateTime(new Date());
        pojo.setModifyTime(new Date());
        repos.vectorConfigs.put("knowledge_vector_enabled", pojo);
    }

    private static class DefaultEnvironment implements KnowledgeMilvusEnvironment {
        @Override
        public String getMilvusUri() {
            return "";
        }

        @Override
        public String getMilvusDatabaseName() {
            return "default";
        }

        @Override
        public String getMilvusCollectionName() {
            return "test";
        }

        @Override
        public Integer getMilvusDimension() {
            return Integer.valueOf(4);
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
    }
}
