package cloud.changlu.agentforge.service.knowledge.vector;

import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeMilvusConfig;
import cloud.changlu.agentforge.service.knowledge.domain.vo.KnowledgeVectorTestVo;
import cloud.changlu.agentforge.service.knowledge.support.KnowledgeConstants;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import io.milvus.client.MilvusServiceClient;
import io.milvus.common.clientenum.ConsistencyLevelEnum;
import io.milvus.grpc.DataType;
import io.milvus.grpc.FieldData;
import io.milvus.grpc.SearchResultData;
import io.milvus.grpc.SearchResults;
import io.milvus.param.ConnectParam;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.collection.CollectionSchemaParam;
import io.milvus.param.collection.CreateCollectionParam;
import io.milvus.param.collection.DropCollectionParam;
import io.milvus.param.collection.FieldType;
import io.milvus.param.collection.FlushParam;
import io.milvus.param.collection.HasCollectionParam;
import io.milvus.param.collection.LoadCollectionParam;
import io.milvus.param.dml.DeleteParam;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.SearchParam;
import io.milvus.param.index.CreateIndexParam;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 基于 milvus-sdk-java 的轻量 Milvus 向量存储封装。
 *
 * <p>集合 schema 与 langchain4j MilvusEmbeddingStore 兼容：
 *
 * <ul>
 *   <li>id：INT64 主键（自增）
 *   <li>vector：FLOAT_VECTOR，维度来自 Milvus 配置
 *   <li>text：VARCHAR，存放分段文本
 *   <li>metadata：JSON，存放 knowledge_id / document_id / visit_url / file_name 等
 * </ul>
 *
 * @author changlu
 * @since 2026-12-27
 */
public class MilvusVectorStore {

    private static final Logger LOGGER = LoggerFactory.getLogger(MilvusVectorStore.class);

    private static final int DEFAULT_VARCHAR_MAX_LENGTH = 65535;
    private static final int DEFAULT_JSON_MAX_LENGTH = 65535;

    private final KnowledgeMilvusConfig config;
    private final Gson gson = new Gson();
    private volatile MilvusServiceClient client;

    public MilvusVectorStore(KnowledgeMilvusConfig config) {
        this.config = config;
    }

    public KnowledgeMilvusConfig getConfig() {
        return config;
    }

    private MilvusServiceClient client() {
        MilvusServiceClient current = client;
        if (current == null) {
            synchronized (this) {
                current = client;
                if (current == null) {
                    ConnectParam.Builder builder =
                            ConnectParam.newBuilder()
                                    .withUri(config.getUri())
                                    .withDatabaseName(config.getDatabaseName());
                    if (config.getUsername() != null && !config.getUsername().trim().isEmpty()) {
                        builder.withAuthorization(config.getUsername(), config.getPassword());
                    }
                    current = new MilvusServiceClient(builder.build());
                    client = current;
                }
            }
        }
        return current;
    }

    public void close() {
        MilvusServiceClient current = client;
        if (current != null) {
            try {
                current.close();
            } catch (Exception e) {
                LOGGER.warn("关闭 Milvus 客户端失败", e);
            }
            client = null;
        }
    }

    private String idFieldName() {
        return defaultIfBlank(config.getIdFieldName(), KnowledgeConstants.DEFAULT_ID_FIELD_NAME);
    }

    private String textFieldName() {
        return defaultIfBlank(
                config.getTextFieldName(), KnowledgeConstants.DEFAULT_TEXT_FIELD_NAME);
    }

    private String metadataFieldName() {
        return defaultIfBlank(
                config.getMetadataFieldName(), KnowledgeConstants.DEFAULT_METADATA_FIELD_NAME);
    }

    private String vectorFieldName() {
        return defaultIfBlank(
                config.getVectorFieldName(), KnowledgeConstants.DEFAULT_VECTOR_FIELD_NAME);
    }

    private static String defaultIfBlank(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    /** 若集合不存在则创建 schema + 索引并加载。 */
    public void ensureCollection(String collectionName, int dimension) {
        MilvusServiceClient serviceClient = client();
        R<Boolean> has =
                serviceClient.hasCollection(
                        HasCollectionParam.newBuilder().withCollectionName(collectionName).build());
        if (has != null && Boolean.TRUE.equals(has.getData())) {
            return;
        }
        List<FieldType> fields = new ArrayList<FieldType>();
        fields.add(
                FieldType.newBuilder()
                        .withName(idFieldName())
                        .withPrimaryKey(true)
                        .withAutoID(true)
                        .withDataType(DataType.Int64)
                        .build());
        fields.add(
                FieldType.newBuilder()
                        .withName(vectorFieldName())
                        .withDataType(DataType.FloatVector)
                        .withDimension(dimension)
                        .build());
        fields.add(
                FieldType.newBuilder()
                        .withName(textFieldName())
                        .withDataType(DataType.VarChar)
                        .withMaxLength(DEFAULT_VARCHAR_MAX_LENGTH)
                        .build());
        fields.add(
                FieldType.newBuilder()
                        .withName(metadataFieldName())
                        .withDataType(DataType.JSON)
                        .build());
        CollectionSchemaParam schema =
                CollectionSchemaParam.newBuilder()
                        .withEnableDynamicField(false)
                        .withFieldTypes(fields)
                        .build();
        R<?> create =
                serviceClient.createCollection(
                        CreateCollectionParam.newBuilder()
                                .withCollectionName(collectionName)
                                .withSchema(schema)
                                .withShardsNum(1)
                                .build());
        checkSuccess(create, "创建 Milvus 集合失败: " + collectionName);
        R<?> index =
                serviceClient.createIndex(
                        CreateIndexParam.newBuilder()
                                .withCollectionName(collectionName)
                                .withFieldName(vectorFieldName())
                                .withIndexType(IndexType.AUTOINDEX)
                                .withMetricType(MetricType.COSINE)
                                .build());
        checkSuccess(index, "创建 Milvus 索引失败: " + collectionName);
        R<?> load =
                serviceClient.loadCollection(
                        LoadCollectionParam.newBuilder()
                                .withCollectionName(collectionName)
                                .build());
        checkSuccess(load, "加载 Milvus 集合失败: " + collectionName);
    }

    /** 写入一条分段向量。 */
    public void insert(
            String collectionName,
            int dimension,
            String text,
            Map<String, Object> metadata,
            List<Float> vector) {
        insertBatch(
                collectionName,
                dimension,
                Collections.singletonList(text),
                Collections.singletonList(metadata),
                Collections.singletonList(vector));
    }

    /** 批量写入。 */
    public void insertBatch(
            String collectionName,
            int dimension,
            List<String> texts,
            List<Map<String, Object>> metadatas,
            List<List<Float>> vectors) {
        if (texts == null || texts.isEmpty()) {
            return;
        }
        ensureCollection(collectionName, dimension);
        MilvusServiceClient serviceClient = client();
        List<String> textValues = new ArrayList<String>();
        List<List<Float>> vectorValues = new ArrayList<List<Float>>();
        for (int i = 0; i < texts.size(); i++) {
            textValues.add(texts.get(i) == null ? "" : texts.get(i));
            vectorValues.add(vectors.get(i));
        }
        List<InsertParam.Field> fields = new ArrayList<InsertParam.Field>();
        fields.add(new InsertParam.Field(vectorFieldName(), vectorValues));
        fields.add(new InsertParam.Field(textFieldName(), textValues));
        fields.add(metadataField(metadatas, texts.size()));
        R<?> insert =
                serviceClient.insert(
                        InsertParam.newBuilder()
                                .withCollectionName(collectionName)
                                .withFields(fields)
                                .build());
        checkSuccess(insert, "写入 Milvus 失败: " + collectionName);
    }

    InsertParam.Field metadataField(List<Map<String, Object>> metadatas, int rowCount) {
        // Milvus SDK 的 JSON 列需要 JsonObject，不能传序列化后的字符串。
        List<JsonObject> values = new ArrayList<>(rowCount);
        for (int i = 0; i < rowCount; i++) {
            Map<String, Object> meta =
                    metadatas != null && i < metadatas.size() ? metadatas.get(i) : null;
            values.add(meta == null ? new JsonObject() : gson.toJsonTree(meta).getAsJsonObject());
        }
        return new InsertParam.Field(metadataFieldName(), values);
    }

    /** 立即刷新集合数据。 */
    public void flush(String collectionName) {
        MilvusServiceClient serviceClient = client();
        try {
            serviceClient.flush(
                    FlushParam.newBuilder()
                            .addCollectionName(collectionName)
                            .withSyncFlush(true)
                            .build());
        } catch (Exception e) {
            LOGGER.warn("刷新 Milvus 集合失败: {}", collectionName, e);
        }
    }

    /** 删除集合中的文档向量（按 knowledge_id + document_id in 条件）。 */
    public void deleteByDocuments(String collectionName, Long knowledgeId, List<Long> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            return;
        }
        String expr =
                metadataFieldName()
                        + "[\""
                        + KnowledgeConstants.META_KNOWLEDGE_ID
                        + "\"] == "
                        + knowledgeId
                        + " and "
                        + metadataFieldName()
                        + "[\""
                        + KnowledgeConstants.META_DOCUMENT_ID
                        + "\"] in "
                        + toLongListExpr(documentIds);
        deleteByExpr(collectionName, expr);
    }

    /** 按表达式删除。 */
    public void deleteByExpr(String collectionName, String expr) {
        MilvusServiceClient serviceClient = client();
        R<?> delete =
                serviceClient.delete(
                        DeleteParam.newBuilder()
                                .withCollectionName(collectionName)
                                .withExpr(expr)
                                .build());
        checkSuccess(delete, "删除 Milvus 数据失败: " + collectionName);
    }

    private static String toLongListExpr(List<Long> ids) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(ids.get(i));
        }
        return sb.append("]").toString();
    }

    /** 删除整个集合。 */
    public void dropCollection(String collectionName) {
        MilvusServiceClient serviceClient = client();
        R<?> drop =
                serviceClient.dropCollection(
                        DropCollectionParam.newBuilder()
                                .withCollectionName(collectionName)
                                .build());
        checkSuccess(drop, "删除 Milvus 集合失败: " + collectionName);
    }

    /** 搜索相似分段。 */
    public List<VectorSearchMatch> search(
            String collectionName,
            int dimension,
            List<Float> queryVector,
            int maxResults,
            double minScore) {
        MilvusServiceClient serviceClient = client();
        R<Boolean> has =
                serviceClient.hasCollection(
                        HasCollectionParam.newBuilder().withCollectionName(collectionName).build());
        if (has == null || !Boolean.TRUE.equals(has.getData())) {
            return Collections.emptyList();
        }
        try {
            serviceClient.loadCollection(
                    LoadCollectionParam.newBuilder().withCollectionName(collectionName).build());
        } catch (Exception ignored) {
            // 已加载时可能抛错，忽略
        }
        List<String> outFields = new ArrayList<String>();
        outFields.add(textFieldName());
        outFields.add(metadataFieldName());
        SearchParam searchParam =
                SearchParam.newBuilder()
                        .withCollectionName(collectionName)
                        .withMetricType(MetricType.COSINE)
                        .withConsistencyLevel(ConsistencyLevelEnum.BOUNDED)
                        .withVectorFieldName(vectorFieldName())
                        .withFloatVectors(Collections.singletonList(queryVector))
                        .withTopK(maxResults)
                        .withOutFields(outFields)
                        .withRoundDecimal(4)
                        .build();
        R<SearchResults> searchResult = serviceClient.search(searchParam);
        checkSuccess(searchResult, "查询 Milvus 失败: " + collectionName);
        SearchResults results = searchResult.getData();
        if (results == null || !results.hasResults()) {
            return Collections.emptyList();
        }
        SearchResultData data = results.getResults();
        List<Float> scores = data.getScoresList();
        List<String> texts = extractStringField(data, textFieldName());
        List<String> metadataJsonList = extractStringField(data, metadataFieldName());
        List<VectorSearchMatch> matches = new ArrayList<VectorSearchMatch>();
        int size = Math.max(scores == null ? 0 : scores.size(), texts.size());
        for (int i = 0; i < size; i++) {
            double score = scores != null && i < scores.size() ? scores.get(i) : 0D;
            if (score < minScore) {
                continue;
            }
            String text = i < texts.size() ? texts.get(i) : "";
            String metaJson = i < metadataJsonList.size() ? metadataJsonList.get(i) : null;
            Map<String, Object> metadata = parseMetadata(metaJson);
            matches.add(new VectorSearchMatch(text, metadata, score));
        }
        return matches;
    }

    Map<String, Object> parseMetadata(String json) {
        if (json == null || json.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            JsonObject obj = gson.fromJson(json, JsonObject.class);
            if (obj != null) {
                for (String key : obj.keySet()) {
                    if (obj.get(key) != null && !obj.get(key).isJsonNull()) {
                        if (KnowledgeConstants.META_DOCUMENT_ID.equals(key)
                                || KnowledgeConstants.META_KNOWLEDGE_ID.equals(key)) {
                            // 从原始 JSON 解析，避免 Object -> Double 丢失大整数精度。
                            map.put(key, obj.get(key).getAsBigDecimal().longValueExact());
                        } else {
                            map.put(key, gson.fromJson(obj.get(key), Object.class));
                        }
                    }
                }
            }
            return map;
        } catch (Exception e) {
            LOGGER.warn("解析 Milvus metadata 失败: {}", json, e);
            return Collections.emptyMap();
        }
    }

    static List<String> extractStringField(SearchResultData data, String fieldName) {
        List<String> values = new ArrayList<String>();
        for (FieldData fieldData : data.getFieldsDataList()) {
            if (fieldName.equals(fieldData.getFieldName())) {
                if (fieldData.getScalars().hasJsonData()) {
                    fieldData
                            .getScalars()
                            .getJsonData()
                            .getDataList()
                            .forEach(value -> values.add(value.toStringUtf8()));
                } else if (fieldData.hasScalars()) {
                    values.addAll(fieldData.getScalars().getStringData().getDataList());
                }
                break;
            }
        }
        return values;
    }

    /** 测试 Milvus 连通性。 */
    public KnowledgeVectorTestVo testConnection() {
        MilvusServiceClient serviceClient = client();
        try {
            R<?> response =
                    serviceClient.listCollections(
                            io.milvus.param.highlevel.collection.ListCollectionsParam.newBuilder()
                                    .build());
            checkSuccess(response, "Milvus 连接失败");
            return new KnowledgeVectorTestVo(true, "Milvus 连接成功", null);
        } catch (Exception e) {
            return new KnowledgeVectorTestVo(false, "Milvus 连接失败: " + rootMessage(e), null);
        }
    }

    private void checkSuccess(R<?> response, String prefix) {
        if (response == null) {
            throw new IllegalStateException(prefix);
        }
        if (response.getStatus() == null
                || response.getStatus().intValue() != R.Status.Success.getCode()) {
            String message = response.getMessage();
            throw new IllegalStateException(prefix + (message == null ? "" : ": " + message));
        }
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current.getMessage() == null
                ? current.getClass().getSimpleName()
                : current.getMessage();
    }

    /** 向量搜索结果。 */
    public static class VectorSearchMatch {
        private final String text;
        private final Map<String, Object> metadata;
        private final double score;

        public VectorSearchMatch(String text, Map<String, Object> metadata, double score) {
            this.text = text;
            this.metadata = metadata == null ? Collections.<String, Object>emptyMap() : metadata;
            this.score = score;
        }

        public String getText() {
            return text;
        }

        public Map<String, Object> getMetadata() {
            return metadata;
        }

        public double getScore() {
            return score;
        }
    }
}
