package cloud.changlu.agentforge.service.knowledge.vector;

import cloud.changlu.agentforge.service.knowledge.domain.config.KnowledgeMilvusConfig;

import com.google.protobuf.ByteString;
import io.milvus.grpc.DataType;
import io.milvus.grpc.FieldData;
import io.milvus.grpc.JSONArray;
import io.milvus.grpc.ScalarField;
import io.milvus.grpc.SearchResultData;
import io.milvus.param.ParamUtils;
import io.milvus.param.collection.FieldType;
import org.junit.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class MilvusMetadataTest {
    @Test
    public void readsKnowledgeAndDocumentIdsWithoutFloatingPointConversion() {
        MilvusVectorStore store = new MilvusVectorStore(new KnowledgeMilvusConfig());
        Map<String, Object> meta =
                store.parseMetadata(
                        "{\"knowledge_id\":8,\"document_id\":9007199254740993,\"h1\":\"文档\"}");
        assertEquals(8L, meta.get("knowledge_id"));
        assertEquals(9007199254740993L, meta.get("document_id"));
        assertEquals("文档", meta.get("h1"));
        assertEquals(8L, store.parseMetadata("{\"document_id\":\"8\"}").get("document_id"));
    }

    @Test
    public void acceptsJsonColumnWithMissingMetadata() {
        MilvusVectorStore store = new MilvusVectorStore(new KnowledgeMilvusConfig());
        FieldType type =
                FieldType.newBuilder().withName("metadata").withDataType(DataType.JSON).build();
        Map<String, Object> meta = Collections.singletonMap("document_id", 8L);
        ParamUtils.checkFieldData(type, store.metadataField(Collections.singletonList(meta), 2));
        ParamUtils.checkFieldData(type, store.metadataField(null, 1));
    }

    @Test
    public void readsUtf8JsonFromSearchResults() {
        String json = "{\"file_name\":\"语雀文档\"}";
        JSONArray.Builder values = JSONArray.newBuilder().addData(ByteString.copyFromUtf8(json));
        SearchResultData data =
                SearchResultData.newBuilder()
                        .addFieldsData(
                                FieldData.newBuilder()
                                        .setFieldName("metadata")
                                        .setScalars(ScalarField.newBuilder().setJsonData(values)))
                        .build();
        assertEquals(
                Collections.singletonList(json),
                MilvusVectorStore.extractStringField(data, "metadata"));
    }
}
