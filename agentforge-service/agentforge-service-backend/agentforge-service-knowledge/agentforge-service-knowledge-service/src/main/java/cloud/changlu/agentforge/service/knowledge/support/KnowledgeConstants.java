package cloud.changlu.agentforge.service.knowledge.support;

/**
 * 知识库模块常量。
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class KnowledgeConstants {

    private KnowledgeConstants() {}

    /** 向量化总开关持久化配置键 */
    public static final String CONFIG_KEY_VECTOR_ENABLED = "knowledge_vector_enabled";

    /** Milvus 配置持久化配置键 */
    public static final String CONFIG_KEY_MILVUS_CONFIG = "knowledge_milvus_config";

    /** 知识库 Embedding 模型持久化配置键 */
    public static final String CONFIG_KEY_EMBEDDING = "knowledge_embedding_config";

    public static final String META_KNOWLEDGE_ID = "knowledge_id";
    public static final String META_DOCUMENT_ID = "document_id";
    public static final String META_VISIT_URL = "visit_url";
    public static final String META_FILE_NAME = "file_name";

    public static final String YUQUE_CONFIG_URL = "url";
    public static final String YUQUE_CONFIG_TOKEN = "token";
    public static final String YUQUE_CONFIG_UUIDS = "uuids";

    public static final int DEFAULT_EMBEDDING_BATCH_SIZE = 10;
    public static final int MAX_EMBEDDING_BATCH_SIZE = 1000;

    public static final int DEFAULT_SEARCH_LIMIT = 20;
    public static final int MAX_SEARCH_LIMIT = 50;
    public static final int VECTOR_CANDIDATE_LIMIT = 50;
    public static final double VECTOR_MIN_SCORE = 0.55D;
    public static final double DEFAULT_KEYWORD_WEIGHT = 0.6D;
    public static final double DEFAULT_SEMANTIC_WEIGHT = 0.4D;

    /** 默认 Milvus 字段名 */
    public static final String DEFAULT_ID_FIELD_NAME = "id";

    public static final String DEFAULT_TEXT_FIELD_NAME = "text";
    public static final String DEFAULT_METADATA_FIELD_NAME = "metadata";
    public static final String DEFAULT_VECTOR_FIELD_NAME = "vector";

    public static final long DEFAULT_USER_ID = 1L;
}
