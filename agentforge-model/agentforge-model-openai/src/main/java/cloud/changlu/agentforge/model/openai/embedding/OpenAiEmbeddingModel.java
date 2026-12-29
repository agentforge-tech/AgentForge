package cloud.changlu.agentforge.model.openai.embedding;

import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.model.embedding.request.EmbeddingRequest;
import cloud.changlu.agentforge.model.embedding.response.EmbeddingResponse;
import cloud.changlu.agentforge.model.exception.ModelException;
import cloud.changlu.agentforge.model.http.HttpRequest;
import cloud.changlu.agentforge.model.http.HttpResponse;
import cloud.changlu.agentforge.model.http.HttpTransport;
import cloud.changlu.agentforge.model.http.JdkHttpTransport;
import cloud.changlu.agentforge.model.internal.json.Json;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI Embeddings implementation of {@link EmbeddingModel}.
 *
 * <p>Works for OpenAI and any OpenAI-compatible embedding endpoint (DashScope compatible mode,
 * Ollama {@code /v1/embeddings}, Xinference, vLLM, etc.) by setting a configurable base URL.
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class OpenAiEmbeddingModel implements EmbeddingModel {

    private static final String DEFAULT_BASE_URL = "https://api.openai.com/v1";

    private final String baseUrl;
    private final String apiKey;
    private final String modelName;
    private final Integer dimensions;
    private final Map<String, String> customHeaders;
    private final HttpTransport httpTransport;
    private final int connectTimeoutMillis;
    private final int readTimeoutMillis;

    private OpenAiEmbeddingModel(Builder builder) {
        this.baseUrl = trimTrailingSlash(builder.baseUrl);
        this.apiKey = builder.apiKey;
        this.modelName = builder.modelName;
        this.dimensions = builder.dimensions;
        this.customHeaders =
                Collections.unmodifiableMap(
                        new LinkedHashMap<String, String>(builder.customHeaders));
        this.httpTransport = builder.httpTransport;
        this.connectTimeoutMillis = builder.connectTimeoutMillis;
        this.readTimeoutMillis = builder.readTimeoutMillis;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static String defaultBaseUrl() {
        return DEFAULT_BASE_URL;
    }

    @Override
    public EmbeddingResponse embed(EmbeddingRequest request) {
        if (request == null || request.getTexts() == null || request.getTexts().isEmpty()) {
            return EmbeddingResponse.builder()
                    .vectors(Collections.<List<Float>>emptyList())
                    .build();
        }
        String resolvedModelName = resolveModelName(request);
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("model", resolvedModelName);
        payload.put("input", request.getTexts());
        Integer dimensionsValue =
                request.getDimensions() == null ? dimensions : request.getDimensions();
        if (dimensionsValue != null && dimensionsValue > 0) {
            payload.put("dimensions", dimensionsValue);
        }
        HttpRequest httpRequest =
                HttpRequest.builder()
                        .url(baseUrl + "/embeddings")
                        .method("POST")
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json")
                        .headers(customHeaders)
                        .body(Json.stringify(payload))
                        .connectTimeoutMillis(connectTimeoutMillis)
                        .readTimeoutMillis(readTimeoutMillis)
                        .build();
        if (apiKey != null && !apiKey.trim().isEmpty()) {
            httpRequest =
                    HttpRequest.builder()
                            .url(httpRequest.url())
                            .method(httpRequest.method())
                            .headers(httpRequest.headers())
                            .header("Authorization", "Bearer " + apiKey)
                            .body(httpRequest.body())
                            .connectTimeoutMillis(httpRequest.connectTimeoutMillis())
                            .readTimeoutMillis(httpRequest.readTimeoutMillis())
                            .build();
        }
        try {
            HttpResponse response = httpTransport.execute(httpRequest);
            if (!response.isSuccessful()) {
                throw new ModelException(
                        "OpenAI embedding request failed with HTTP " + response.statusCode(),
                        response.statusCode(),
                        response.body());
            }
            return parseResponse(response.body(), request.getTexts().size());
        } catch (IOException e) {
            throw new ModelException("OpenAI embedding request failed", e);
        }
    }

    private String resolveModelName(EmbeddingRequest request) {
        String model = request.getModelName();
        if (model == null || model.trim().isEmpty()) {
            model = modelName;
        }
        if (model == null || model.trim().isEmpty()) {
            throw new IllegalStateException("OpenAI embedding modelName must be configured");
        }
        return model.trim();
    }

    private EmbeddingResponse parseResponse(String body, int expectedSize) {
        Map<String, Object> root = Json.parseObject(body);
        List<Object> data = Json.array(root.get("data"));
        if (data == null || data.isEmpty()) {
            throw new ModelException("OpenAI embedding response does not contain data", null, body);
        }
        List<Object[]> ordered = new ArrayList<Object[]>();
        for (int i = 0; i < data.size(); i++) {
            Map<String, Object> item = Json.object(data.get(i));
            if (item == null) {
                continue;
            }
            int index = (int) Json.longValue(item.get("index"), i);
            List<Object> rawVector = Json.array(item.get("embedding"));
            if (rawVector == null) {
                continue;
            }
            ordered.add(new Object[] {index, toFloatList(rawVector)});
        }
        // Sort by index to guarantee response order matches request order.
        Collections.sort(
                ordered,
                (left, right) ->
                        Integer.compare(
                                ((Integer) left[0]).intValue(), ((Integer) right[0]).intValue()));
        List<List<Float>> vectors = new ArrayList<List<Float>>();
        for (Object[] pair : ordered) {
            @SuppressWarnings("unchecked")
            List<Float> vector = (List<Float>) pair[1];
            vectors.add(vector);
        }
        if (expectedSize > 0 && vectors.size() != expectedSize) {
            // Provider may drop blank inputs; return what we have and let caller check.
            if (vectors.isEmpty()) {
                throw new ModelException(
                        "OpenAI embedding response does not contain any vector", null, body);
            }
        }
        Integer tokens = null;
        Map<String, Object> usage = Json.object(root.get("usage"));
        if (usage != null && usage.get("prompt_tokens") != null) {
            tokens = Integer.valueOf((int) Json.longValue(usage.get("prompt_tokens"), 0L));
        }
        return EmbeddingResponse.builder().vectors(vectors).inputTokens(tokens).build();
    }

    private static List<Float> toFloatList(List<Object> rawVector) {
        List<Float> vector = new ArrayList<Float>(rawVector.size());
        for (Object raw : rawVector) {
            if (raw instanceof Number) {
                vector.add(Float.valueOf(((Number) raw).floatValue()));
            } else {
                try {
                    vector.add(Float.valueOf(String.valueOf(raw)));
                } catch (NumberFormatException e) {
                    vector.add(Float.valueOf(0F));
                }
            }
        }
        return vector;
    }

    private static String trimTrailingSlash(String value) {
        String result = value == null || value.trim().isEmpty() ? DEFAULT_BASE_URL : value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    public static final class Builder {
        private String baseUrl = DEFAULT_BASE_URL;
        private String apiKey;
        private String modelName;
        private Integer dimensions;
        private final Map<String, String> customHeaders = new LinkedHashMap<String, String>();
        private HttpTransport httpTransport = new JdkHttpTransport();
        private int connectTimeoutMillis = 10_000;
        private int readTimeoutMillis = 60_000;

        private Builder() {}

        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        public Builder apiKey(String apiKey) {
            this.apiKey = apiKey;
            return this;
        }

        public Builder modelName(String modelName) {
            this.modelName = modelName;
            return this;
        }

        public Builder dimensions(Integer dimensions) {
            this.dimensions = dimensions;
            return this;
        }

        public Builder customHeader(String name, String value) {
            if (name != null && value != null) {
                this.customHeaders.put(name, value);
            }
            return this;
        }

        public Builder httpTransport(HttpTransport httpTransport) {
            if (httpTransport == null) {
                throw new IllegalArgumentException("httpTransport must not be null");
            }
            this.httpTransport = httpTransport;
            return this;
        }

        public Builder connectTimeoutMillis(int connectTimeoutMillis) {
            this.connectTimeoutMillis = connectTimeoutMillis;
            return this;
        }

        public Builder readTimeoutMillis(int readTimeoutMillis) {
            this.readTimeoutMillis = readTimeoutMillis;
            return this;
        }

        public OpenAiEmbeddingModel build() {
            return new OpenAiEmbeddingModel(this);
        }
    }
}
