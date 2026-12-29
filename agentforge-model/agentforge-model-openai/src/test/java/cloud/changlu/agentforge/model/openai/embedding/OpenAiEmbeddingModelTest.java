package cloud.changlu.agentforge.model.openai.embedding;

import cloud.changlu.agentforge.model.embedding.request.EmbeddingRequest;
import cloud.changlu.agentforge.model.embedding.response.EmbeddingResponse;
import cloud.changlu.agentforge.model.exception.ModelException;
import cloud.changlu.agentforge.model.http.HttpRequest;
import cloud.changlu.agentforge.model.http.HttpResponse;
import cloud.changlu.agentforge.model.http.HttpTransport;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** {@link OpenAiEmbeddingModel} 请求构建与响应解析。 */
public class OpenAiEmbeddingModelTest {

    private static class RecordingTransport implements HttpTransport {
        final List<HttpRequest> requests = new ArrayList<HttpRequest>();
        HttpResponse response;

        @Override
        public HttpResponse execute(HttpRequest request) throws IOException {
            requests.add(request);
            return response;
        }
    }

    @Test
    public void shouldCallEmbeddingsEndpointAndParseVectors() {
        RecordingTransport transport = new RecordingTransport();
        transport.response =
                new HttpResponse(
                        200,
                        "{\"data\":[{\"index\":1,\"embedding\":[3.0,4.0]},{\"index\":0,\"embedding\":[1.0,2.0]}],\"usage\":{\"prompt_tokens\":7}}");
        OpenAiEmbeddingModel model =
                OpenAiEmbeddingModel.builder()
                        .baseUrl("http://localhost:9997/v1/")
                        .apiKey("test-key")
                        .modelName("conan-embedding-v1")
                        .dimensions(Integer.valueOf(2))
                        .httpTransport(transport)
                        .build();
        EmbeddingResponse response =
                model.embed(EmbeddingRequest.builder().texts(Arrays.asList("a", "b")).build());

        assertEquals(1, transport.requests.size());
        HttpRequest request = transport.requests.get(0);
        assertEquals("http://localhost:9997/v1/embeddings", request.url());
        assertEquals("Bearer test-key", request.headers().get("Authorization"));
        assertTrue(request.body().contains("\"model\":\"conan-embedding-v1\""));
        assertTrue(request.body().contains("\"dimensions\":2"));

        // 按 index 排序还原请求顺序
        assertEquals(2, response.getVectors().size());
        assertEquals(Float.valueOf(1F), response.getVectors().get(0).get(0));
        assertEquals(Float.valueOf(3F), response.getVectors().get(1).get(0));
        assertEquals(Integer.valueOf(7), response.getInputTokens());
    }

    @Test
    public void shouldSupportSingleTextConvenienceMethod() {
        RecordingTransport transport = new RecordingTransport();
        transport.response =
                new HttpResponse(200, "{\"data\":[{\"index\":0,\"embedding\":[0.1,0.2]}]}");
        OpenAiEmbeddingModel model =
                OpenAiEmbeddingModel.builder()
                        .baseUrl("http://localhost:9997/v1")
                        .modelName("conan-embedding-v1")
                        .httpTransport(transport)
                        .build();
        List<Float> vector = model.embed("hello");
        assertEquals(2, vector.size());
        // 未配置 apiKey 时不带 Authorization
        assertTrue(!transport.requests.get(0).headers().containsKey("Authorization"));
    }

    @Test(expected = ModelException.class)
    public void shouldThrowOnHttpError() {
        RecordingTransport transport = new RecordingTransport();
        transport.response = new HttpResponse(401, "unauthorized");
        OpenAiEmbeddingModel model =
                OpenAiEmbeddingModel.builder()
                        .baseUrl("http://localhost:9997/v1")
                        .modelName("m")
                        .httpTransport(transport)
                        .build();
        model.embed("x");
    }

    @Test(expected = ModelException.class)
    public void shouldThrowWhenResponseHasNoData() {
        RecordingTransport transport = new RecordingTransport();
        transport.response = new HttpResponse(200, "{}");
        OpenAiEmbeddingModel model =
                OpenAiEmbeddingModel.builder()
                        .baseUrl("http://localhost:9997/v1")
                        .modelName("m")
                        .httpTransport(transport)
                        .build();
        model.embed("x");
    }

    @Test
    public void shouldNotSendAuthorizationWhenApiKeyBlank() {
        RecordingTransport transport = new RecordingTransport();
        transport.response =
                new HttpResponse(200, "{\"data\":[{\"index\":0,\"embedding\":[1.0]}]}");
        OpenAiEmbeddingModel model =
                OpenAiEmbeddingModel.builder()
                        .baseUrl("http://localhost:9997/v1")
                        .apiKey("  ")
                        .modelName("m")
                        .httpTransport(transport)
                        .build();
        assertNotNull(model.embed("x"));
        assertTrue(!transport.requests.get(0).headers().containsKey("Authorization"));
    }
}
