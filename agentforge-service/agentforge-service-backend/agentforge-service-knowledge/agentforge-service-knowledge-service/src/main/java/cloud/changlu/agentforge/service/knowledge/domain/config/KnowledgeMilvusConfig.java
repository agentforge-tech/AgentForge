package cloud.changlu.agentforge.service.knowledge.domain.config;

/**
 * 知识库 Milvus 连接与集合配置。
 *
 * <p>对应持久化配置项 {@code knowledge_milvus_config} 的 JSON 结构。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeMilvusConfig {

    private String uri;
    private String databaseName;
    private String collectionName;
    private Integer dimension;
    private Integer embeddingBatchSize;
    private String username;
    private String password;
    private Boolean retrieveEmbeddingsOnSearch;
    private String idFieldName;
    private String textFieldName;
    private String metadataFieldName;
    private String vectorFieldName;

    public String getUri() {
        return uri;
    }

    public void setUri(String uri) {
        this.uri = uri;
    }

    public String getDatabaseName() {
        return databaseName;
    }

    public void setDatabaseName(String databaseName) {
        this.databaseName = databaseName;
    }

    public String getCollectionName() {
        return collectionName;
    }

    public void setCollectionName(String collectionName) {
        this.collectionName = collectionName;
    }

    public Integer getDimension() {
        return dimension;
    }

    public void setDimension(Integer dimension) {
        this.dimension = dimension;
    }

    public Integer getEmbeddingBatchSize() {
        return embeddingBatchSize;
    }

    public void setEmbeddingBatchSize(Integer embeddingBatchSize) {
        this.embeddingBatchSize = embeddingBatchSize;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Boolean getRetrieveEmbeddingsOnSearch() {
        return retrieveEmbeddingsOnSearch;
    }

    public void setRetrieveEmbeddingsOnSearch(Boolean retrieveEmbeddingsOnSearch) {
        this.retrieveEmbeddingsOnSearch = retrieveEmbeddingsOnSearch;
    }

    public String getIdFieldName() {
        return idFieldName;
    }

    public void setIdFieldName(String idFieldName) {
        this.idFieldName = idFieldName;
    }

    public String getTextFieldName() {
        return textFieldName;
    }

    public void setTextFieldName(String textFieldName) {
        this.textFieldName = textFieldName;
    }

    public String getMetadataFieldName() {
        return metadataFieldName;
    }

    public void setMetadataFieldName(String metadataFieldName) {
        this.metadataFieldName = metadataFieldName;
    }

    public String getVectorFieldName() {
        return vectorFieldName;
    }

    public void setVectorFieldName(String vectorFieldName) {
        this.vectorFieldName = vectorFieldName;
    }
}
