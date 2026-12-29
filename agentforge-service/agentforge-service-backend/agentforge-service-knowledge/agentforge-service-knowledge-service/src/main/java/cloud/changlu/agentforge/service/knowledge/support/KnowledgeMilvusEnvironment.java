package cloud.changlu.agentforge.service.knowledge.support;

/**
 * Milvus 默认配置来源，由宿主应用通过 application.yml 提供。
 *
 * <p>首次启动且持久化配置缺失时，{@code KnowledgeVectorConfigService} 从此接口读取默认参数写入数据库。
 *
 * @author changlu
 * @since 2026-12-27
 */
public interface KnowledgeMilvusEnvironment {

    String getMilvusUri();

    String getMilvusDatabaseName();

    String getMilvusCollectionName();

    Integer getMilvusDimension();

    String getMilvusUsername();

    String getMilvusPassword();

    boolean isMilvusRetrieveEmbeddingsOnSearch();

    String getMilvusIdFieldName();

    String getMilvusTextFieldName();

    String getMilvusMetadataFieldName();

    String getMilvusVectorFieldName();
}
