package cloud.changlu.agentforge.model.xinference.chat;

import cloud.changlu.agentforge.model.chat.ChatCall;
import cloud.changlu.agentforge.model.chat.ChatModel;
import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.request.ChatRequestParameters;
import cloud.changlu.agentforge.model.chat.request.DefaultChatRequestParameters;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.chat.response.FinishReason;
import cloud.changlu.agentforge.model.chat.response.TokenUsage;
import cloud.changlu.agentforge.model.exception.ModelException;
import cloud.changlu.agentforge.model.http.HttpCall;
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
 * Xinference（OpenAI-compatible Chat Completions）实现的 {@link ChatModel}。
 *
 * <p>Xinference 的函数调用协议与 OpenAI 保持一致（{@code tools} / {@code tool_choice} / {@code
 * tool_calls}），因此线上报文差异只集中在推理控制上：
 *
 * <ul>
 *   <li>{@code reasoning_effort}：部分模型（如 Qwen4）支持 {@code off/low/medium/high/xhigh}；
 *   <li>{@code chat_template_kwargs.enable_thinking}：llama.cpp 引擎下关闭思考的实际开关；
 *   <li>响应思考内容可能出现在 {@code reasoning_content} 或 {@code thinking}。
 * </ul>
 *
 * <p>已用真实实例（llama.cpp 引擎 + GGUF 模型）验证：仅设置 {@code reasoning_effort=off} 不足以关闭思考，必需同时下发 {@code
 * chat_template_kwargs.enable_thinking=false}，因此 {@link Builder#disableThinking(boolean)} 会同时写入两者。
 *
 * @author changlu
 * @since 2026-12-22
 */
public final class XinferenceChatModel implements ChatModel {

    /** Xinference 服务默认地址（本地单机部署）。 */
    private static final String DEFAULT_BASE_URL = "http://127.0.0.1:9997/v1";

    private final String baseUrl;
    private final String apiKey;
    private final DefaultChatRequestParameters defaultParameters;
    private final Map<String, String> customHeaders;
    private final HttpTransport httpTransport;
    private final int connectTimeoutMillis;
    private final int readTimeoutMillis;
    private final boolean returnThinking;
    private final Boolean disableThinking;
    private final String reasoningEffort;

    private XinferenceChatModel(Builder builder) {
        this.baseUrl = trimTrailingSlash(builder.baseUrl);
        this.apiKey = builder.apiKey;
        this.defaultParameters =
                DefaultChatRequestParameters.builder()
                        .modelName(builder.modelName)
                        .temperature(builder.temperature)
                        .maxTokens(builder.maxTokens)
                        .topP(builder.topP)
                        .stopSequences(builder.stopSequences)
                        .customParameters(builder.customParameters)
                        .build();
        this.customHeaders =
                Collections.unmodifiableMap(
                        new LinkedHashMap<String, String>(builder.customHeaders));
        this.httpTransport = builder.httpTransport;
        this.connectTimeoutMillis = builder.connectTimeoutMillis;
        this.readTimeoutMillis = builder.readTimeoutMillis;
        this.returnThinking = builder.returnThinking;
        this.disableThinking = builder.disableThinking;
        this.reasoningEffort = builder.reasoningEffort;
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public ChatResponse chat(ChatRequest chatRequest) {
        return newCall(chatRequest).execute();
    }

    @Override
    public ChatCall newCall(ChatRequest chatRequest) {
        if (chatRequest == null) {
            throw new IllegalArgumentException("chatRequest must not be null");
        }
        DefaultChatRequestParameters parameters =
                DefaultChatRequestParameters.merge(defaultParameters, chatRequest.parameters());
        requireModelName(parameters.modelName());

        Map<String, Object> payload = buildPayload(chatRequest, parameters);
        HttpRequest request =
                HttpRequest.builder()
                        .url(baseUrl + "/chat/completions")
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json")
                        .headers(customHeaders)
                        .body(Json.stringify(payload))
                        .connectTimeoutMillis(connectTimeoutMillis)
                        .readTimeoutMillis(readTimeoutMillis)
                        .build();

        if (apiKey != null && !apiKey.trim().isEmpty()) {
            request = copyWithHeader(request, "Authorization", "Bearer " + apiKey);
        }

        final HttpCall httpCall = httpTransport.newCall(request);
        return new ChatCall() {
            @Override
            public ChatResponse execute() {
                try {
                    HttpResponse response = httpCall.execute();
                    if (!response.isSuccessful()) {
                        throw new ModelException(
                                "Xinference request failed with HTTP " + response.statusCode(),
                                response.statusCode(),
                                response.body());
                    }
                    return parseResponse(
                            response.body(), returnThinking, Boolean.TRUE.equals(disableThinking));
                } catch (IOException e) {
                    throw new ModelException("Xinference request failed", e);
                }
            }

            @Override
            public boolean cancel() {
                return httpCall.cancel();
            }

            @Override
            public boolean isCancelled() {
                return httpCall.isCancelled();
            }
        };
    }

    private Map<String, Object> buildPayload(
            ChatRequest request, ChatRequestParameters parameters) {
        LinkedHashMap<String, Object> payload = new LinkedHashMap<String, Object>();
        if (parameters.customParameters() != null) {
            payload.putAll(parameters.customParameters());
        }
        payload.put("model", parameters.modelName());
        payload.put("messages", XinferenceProtocol.serialize(request.messages()));
        putIfNotNull(payload, "temperature", parameters.temperature());
        putIfNotNull(payload, "max_tokens", parameters.maxTokens());
        putIfNotNull(payload, "top_p", parameters.topP());
        putIfNotNull(payload, "stop", parameters.stopSequences());
        if (parameters.tools() != null && !parameters.tools().isEmpty()) {
            payload.put("tools", XinferenceProtocol.serializeTools(parameters.tools()));
        }
        putIfNotNull(payload, "tool_choice", XinferenceProtocol.toolChoice(parameters));

        applyReasoningControls(payload);
        return payload;
    }

    /** 写入 Xinference 的推理开关，不覆盖调用方通过 customParameters 显式提供的同名配置。 */
    private void applyReasoningControls(Map<String, Object> payload) {
        if (reasoningEffort != null && !payload.containsKey("reasoning_effort")) {
            payload.put("reasoning_effort", reasoningEffort);
        }
        if (disableThinking == null) {
            return;
        }
        Object existing = payload.get("chat_template_kwargs");
        Map<String, Object> templateKwargs = new LinkedHashMap<String, Object>();
        if (existing instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> casted = (Map<String, Object>) existing;
            templateKwargs.putAll(casted);
        }
        // 调用方已显式指定 enable_thinking 时以其为准
        if (!templateKwargs.containsKey("enable_thinking")) {
            templateKwargs.put("enable_thinking", !disableThinking);
        }
        payload.put("chat_template_kwargs", templateKwargs);
        if (disableThinking
                && reasoningEffort == null
                && !payload.containsKey("reasoning_effort")) {
            // llama.cpp 引擎下 enable_thinking=false 单独生效即可；部分模型需 reasoning_effort 才不输出思考
            payload.put("reasoning_effort", "off");
        }
    }

    private static ChatResponse parseResponse(
            String body, boolean returnThinking, boolean thinkingDisabled) {
        Map<String, Object> root = Json.parseObject(body);
        List<Object> choices = Json.array(root.get("choices"));
        if (choices == null || choices.isEmpty()) {
            throw new ModelException("Xinference response does not contain choices", null, body);
        }
        Map<String, Object> choice = Json.object(choices.get(0));
        Map<String, Object> message = choice == null ? null : Json.object(choice.get("message"));
        if (message == null) {
            throw new ModelException("Xinference response does not contain a message", null, body);
        }

        // extractContent 在缺失时返回空串，因此这里只需处理「仅有工具调用」的场景
        String text = XinferenceProtocol.extractContent(message.get("content"));
        String reasoningContent = XinferenceProtocol.extractThinking(message);

        // 该部署（llama.cpp 引擎 + GGUF）在关闭思考时仍可能把答案写进 reasoning_content，
        // 此时正文为空。已关闭思考则不存在思考阶段，该字段即答案，需回填为正文。
        if (text.isEmpty() && thinkingDisabled && reasoningContent != null) {
            text = reasoningContent;
        }

        String thinking = returnThinking && !thinkingDisabled ? reasoningContent : null;
        List<Object> toolCalls = Json.array(message.get("tool_calls"));
        List<ToolExecutionRequest> toolExecutionRequests =
                XinferenceProtocol.parseToolCalls(toolCalls);
        // 纯文本响应保留历史上的空串语义；仅有工具调用时保持 null
        String messageText =
                toolExecutionRequests.isEmpty() ? text : (text.isEmpty() ? null : text);
        AiMessage aiMessage =
                AiMessage.builder()
                        .text(messageText)
                        .thinking(thinking)
                        .toolExecutionRequests(toolExecutionRequests)
                        .build();
        ChatResponse.Builder response =
                ChatResponse.builder()
                        .aiMessage(aiMessage)
                        .finishReason(mapFinishReason(choice.get("finish_reason")))
                        .metadata("id", root.get("id"))
                        .metadata("model", root.get("model"))
                        .metadata("created", root.get("created"))
                        .metadata("systemFingerprint", root.get("system_fingerprint"));

        Map<String, Object> usage = Json.object(root.get("usage"));
        if (usage != null) {
            long input = Json.longValue(usage.get("prompt_tokens"), 0L);
            long output = Json.longValue(usage.get("completion_tokens"), 0L);
            long total = Json.longValue(usage.get("total_tokens"), input + output);
            long cached = cachedTokens(usage);
            response.tokenUsage(new TokenUsage(input, output, total, cached));
        }
        return response.build();
    }

    /**
     * 读取缓存命中的输入 token：Chat Completions 官方字段为 {@code
     * usage.prompt_tokens_details.cached_tokens}，Xinference 的 llama.cpp 引擎同样填充该字段（对应 {@code
     * timings.cache_n}）。
     *
     * @see <a href="https://platform.openai.com/docs/guides/prompt-caching">OpenAI Prompt
     *     caching</a>
     */
    private static long cachedTokens(Map<String, Object> usage) {
        Map<String, Object> details = Json.object(usage.get("prompt_tokens_details"));
        long cached = details == null ? 0L : Json.longValue(details.get("cached_tokens"), 0L);
        return Math.max(0L, cached);
    }

    static FinishReason mapFinishReason(Object reasonValue) {
        String reason = Json.string(reasonValue);
        if (reason == null) return null;
        if ("stop".equals(reason)) return FinishReason.STOP;
        if ("length".equals(reason)) return FinishReason.LENGTH;
        if ("tool_calls".equals(reason) || "function_call".equals(reason))
            return FinishReason.TOOL_EXECUTION;
        if ("content_filter".equals(reason)) return FinishReason.CONTENT_FILTER;
        return FinishReason.OTHER;
    }

    private static HttpRequest copyWithHeader(HttpRequest source, String name, String value) {
        return HttpRequest.builder()
                .url(source.url())
                .method(source.method())
                .headers(source.headers())
                .header(name, value)
                .body(source.body())
                .connectTimeoutMillis(source.connectTimeoutMillis())
                .readTimeoutMillis(source.readTimeoutMillis())
                .build();
    }

    private static void putIfNotNull(Map<String, Object> map, String key, Object value) {
        if (value != null) map.put(key, value);
    }

    private static void requireModelName(String modelName) {
        if (modelName == null || modelName.trim().isEmpty()) {
            throw new IllegalStateException(
                    "Xinference modelName must be configured on the model or request");
        }
    }

    private static String trimTrailingSlash(String value) {
        String result = value == null || value.trim().isEmpty() ? DEFAULT_BASE_URL : value.trim();
        while (result.endsWith("/")) result = result.substring(0, result.length() - 1);
        return result;
    }

    /** {@link XinferenceChatModel} 构建器。 */
    public static final class Builder {
        private String baseUrl = DEFAULT_BASE_URL;
        private String apiKey;
        private String modelName;
        private Double temperature;
        private Integer maxTokens;
        private Double topP;
        private List<String> stopSequences;
        private final Map<String, Object> customParameters = new LinkedHashMap<String, Object>();
        private final Map<String, String> customHeaders = new LinkedHashMap<String, String>();
        private HttpTransport httpTransport = new JdkHttpTransport();
        private int connectTimeoutMillis = 10_000;
        private int readTimeoutMillis = 60_000;
        private boolean returnThinking = true;
        private Boolean disableThinking;
        private String reasoningEffort;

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

        public Builder temperature(Double temperature) {
            this.temperature = temperature;
            return this;
        }

        public Builder maxTokens(Integer maxTokens) {
            this.maxTokens = maxTokens;
            return this;
        }

        public Builder topP(Double topP) {
            this.topP = topP;
            return this;
        }

        /**
         * 是否把思考内容（{@code reasoning_content}）回传给调用方。
         *
         * <p>仅影响本地是否解析与透出，不改变请求侧是否开启思考。
         *
         * @param returnThinking {@code false} 时丢弃思考内容
         * @return this
         */
        public Builder returnThinking(boolean returnThinking) {
            this.returnThinking = returnThinking;
            return this;
        }

        /**
         * 请求侧关闭模型思考模式。
         *
         * <p>同时下发 {@code chat_template_kwargs.enable_thinking=false} 与 {@code
         * reasoning_effort=off}：实测 llama.cpp 引擎下前者是关键开关，后者用于支持该参数的模型。
         *
         * @param disableThinking {@code true} 关闭思考
         * @return this
         */
        public Builder disableThinking(boolean disableThinking) {
            this.disableThinking = Boolean.valueOf(disableThinking);
            return this;
        }

        /**
         * 显式指定 {@code reasoning_effort}（如 {@code off/none/low/medium/high/xhigh}）。
         *
         * <p>优先级高于 {@link #disableThinking(boolean)} 的兜底值，但不覆盖 {@code customParameters} 中的同名配置。
         *
         * @param reasoningEffort Xinference 支持的推理强度
         * @return this
         */
        public Builder reasoningEffort(String reasoningEffort) {
            this.reasoningEffort = reasoningEffort;
            return this;
        }

        public Builder stopSequences(List<String> stopSequences) {
            this.stopSequences =
                    stopSequences == null ? null : new ArrayList<String>(stopSequences);
            return this;
        }

        public Builder customParameter(String name, Object value) {
            if (name != null) this.customParameters.put(name, value);
            return this;
        }

        public Builder customHeader(String name, String value) {
            if (name != null && value != null) this.customHeaders.put(name, value);
            return this;
        }

        public Builder httpTransport(HttpTransport httpTransport) {
            if (httpTransport == null)
                throw new IllegalArgumentException("httpTransport must not be null");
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

        public XinferenceChatModel build() {
            return new XinferenceChatModel(this);
        }
    }
}
