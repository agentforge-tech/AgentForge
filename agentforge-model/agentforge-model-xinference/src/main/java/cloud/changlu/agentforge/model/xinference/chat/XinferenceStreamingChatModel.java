package cloud.changlu.agentforge.model.xinference.chat;

import cloud.changlu.agentforge.model.cancel.CancellationHandle;
import cloud.changlu.agentforge.model.chat.StreamingChatModel;
import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.request.ChatRequestParameters;
import cloud.changlu.agentforge.model.chat.request.DefaultChatRequestParameters;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.chat.response.FinishReason;
import cloud.changlu.agentforge.model.chat.response.StreamingChatResponseHandler;
import cloud.changlu.agentforge.model.chat.response.TokenUsage;
import cloud.changlu.agentforge.model.exception.ModelException;
import cloud.changlu.agentforge.model.http.HttpRequest;
import cloud.changlu.agentforge.model.http.HttpTransport;
import cloud.changlu.agentforge.model.http.JdkHttpTransport;
import cloud.changlu.agentforge.model.http.StreamingHttpResponseHandler;
import cloud.changlu.agentforge.model.internal.json.Json;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Xinference（OpenAI-compatible Chat Completions）流式实现的 {@link StreamingChatModel}。
 *
 * <p>请求固定携带 {@code stream=true} 与 {@code stream_options.include_usage=true}：后者用于在最后一帧取得
 * usage（Xinference 支持，实测会在 {@code choices=[]} 的帧里返回 {@code usage}）。
 *
 * <p>函数调用分片合并规则（已对真实 Xinference 实例验证）：
 *
 * <ul>
 *   <li>首个分片带 {@code index}、{@code id}、{@code type} 与 {@code function.name}；
 *   <li>后续分片只带 {@code index} 与 {@code function.arguments} 的增量字符串；
 *   <li>并行调用时 {@code index} 递增（0、1、…），因此必须按 index 分组累加而不是追加到单个缓冲；
 *   <li>结束帧的 {@code finish_reason} 为 {@code tool_calls}。
 * </ul>
 *
 * @author changlu
 * @since 2026-12-22
 */
public class XinferenceStreamingChatModel implements StreamingChatModel {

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

    private XinferenceStreamingChatModel(Builder builder) {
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
    public void chat(ChatRequest chatRequest, StreamingChatResponseHandler handler) {
        chatCancellable(chatRequest, handler);
    }

    @Override
    public CancellationHandle chatCancellable(
            ChatRequest chatRequest, StreamingChatResponseHandler handler) {
        if (chatRequest == null) {
            throw new IllegalArgumentException("chatRequest must not be null");
        }
        if (handler == null) {
            throw new IllegalArgumentException("handler must not be null");
        }

        DefaultChatRequestParameters parameters =
                DefaultChatRequestParameters.merge(defaultParameters, chatRequest.parameters());
        requireModelName(parameters.modelName());

        HttpRequest request =
                HttpRequest.builder()
                        .url(baseUrl + "/chat/completions")
                        .header("Content-Type", "application/json")
                        .header("Accept", "text/event-stream")
                        .headers(customHeaders)
                        .body(Json.stringify(buildPayload(chatRequest, parameters)))
                        .connectTimeoutMillis(connectTimeoutMillis)
                        .readTimeoutMillis(readTimeoutMillis)
                        .build();

        if (apiKey != null && !apiKey.trim().isEmpty()) {
            request = copyWithHeader(request, "Authorization", "Bearer " + apiKey);
        }

        final XinferenceStreamState state =
                new XinferenceStreamState(
                        handler, returnThinking, Boolean.TRUE.equals(disableThinking));
        try {
            return httpTransport.executeStreamingCancellable(request, state);
        } catch (Throwable error) {
            state.onError(error);
            return CancellationHandle.NONE;
        }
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

        // 流式是此模型的固有属性，不允许被 customParameters 覆盖
        payload.put("stream", Boolean.TRUE);
        LinkedHashMap<String, Object> streamOptions = new LinkedHashMap<String, Object>();
        streamOptions.put("include_usage", Boolean.TRUE);
        payload.put("stream_options", streamOptions);
        return payload;
    }

    /** 与非流式逻辑保持一致：推理开关不覆盖调用方显式配置。 */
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
        if (!templateKwargs.containsKey("enable_thinking")) {
            templateKwargs.put("enable_thinking", !disableThinking);
        }
        payload.put("chat_template_kwargs", templateKwargs);
        if (disableThinking
                && reasoningEffort == null
                && !payload.containsKey("reasoning_effort")) {
            payload.put("reasoning_effort", "off");
        }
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

    /**
     * 累积 Xinference SSE 分片并映射为 AgentForge 流式回调。
     *
     * @author changlu
     * @since 2026-12-22
     */
    private static final class XinferenceStreamState implements StreamingHttpResponseHandler {

        private final StreamingChatResponseHandler handler;
        private final boolean returnThinking;

        /** 请求侧是否已关闭思考：关闭后 reasoning_content 承载的是答案而非思考。 */
        private final boolean thinkingDisabled;

        private final StringBuilder text = new StringBuilder();
        private final StringBuilder thinking = new StringBuilder();
        private final StringBuilder errorBody = new StringBuilder();
        private final Map<String, Object> metadata = new LinkedHashMap<String, Object>();
        private final Map<Integer, ToolCallAccumulator> toolCallAccumulators =
                new LinkedHashMap<Integer, ToolCallAccumulator>();
        private int fallbackToolCallIndex;

        private int statusCode = -1;
        private FinishReason finishReason;
        private TokenUsage tokenUsage;
        private boolean terminated;

        private XinferenceStreamState(
                StreamingChatResponseHandler handler,
                boolean returnThinking,
                boolean thinkingDisabled) {
            this.handler = handler;
            this.returnThinking = returnThinking;
            this.thinkingDisabled = thinkingDisabled;
        }

        @Override
        public synchronized void onOpen(int statusCode, Map<String, List<String>> headers) {
            if (terminated) return;
            this.statusCode = statusCode;
        }

        @Override
        public synchronized void onLine(String line) {
            if (terminated) return;

            if (!isSuccessfulStatus(statusCode)) {
                if (line != null) {
                    if (errorBody.length() > 0) errorBody.append('\n');
                    errorBody.append(line);
                }
                return;
            }

            if (line == null) return;
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith(":")) return;
            if (!trimmed.startsWith("data:")) return;

            String data = trimmed.substring("data:".length()).trim();
            if (data.isEmpty()) return;
            if ("[DONE]".equals(data)) {
                complete();
                return;
            }

            try {
                applyChunk(Json.parseObject(data));
            } catch (Throwable error) {
                fail(new ModelException("Failed to parse Xinference streaming response", error));
            }
        }

        @Override
        public synchronized void onComplete() {
            if (terminated) return;
            if (!isSuccessfulStatus(statusCode)) {
                fail(
                        new ModelException(
                                "Xinference streaming request failed with HTTP " + statusCode,
                                statusCode,
                                errorBody.toString()));
                return;
            }
            complete();
        }

        @Override
        public synchronized void onError(Throwable error) {
            if (error instanceof ModelException) {
                fail(error);
            } else {
                fail(new ModelException("Xinference streaming request failed", error));
            }
        }

        private void applyChunk(Map<String, Object> root) {
            putMetadata("id", root.get("id"));
            putMetadata("model", root.get("model"));
            putMetadata("created", root.get("created"));
            putMetadata("systemFingerprint", root.get("system_fingerprint"));

            Map<String, Object> usage = Json.object(root.get("usage"));
            if (usage != null) {
                long input = Json.longValue(usage.get("prompt_tokens"), 0L);
                long output = Json.longValue(usage.get("completion_tokens"), 0L);
                long total = Json.longValue(usage.get("total_tokens"), input + output);
                long cached = cachedTokens(usage);
                tokenUsage = new TokenUsage(input, output, total, cached);
            }

            List<Object> choices = Json.array(root.get("choices"));
            if (choices == null || choices.isEmpty()) return;

            Map<String, Object> choice = Json.object(choices.get(0));
            if (choice == null) return;

            FinishReason mappedFinishReason =
                    XinferenceChatModel.mapFinishReason(choice.get("finish_reason"));
            if (mappedFinishReason != null) {
                finishReason = mappedFinishReason;
            }

            Map<String, Object> delta = Json.object(choice.get("delta"));
            if (delta == null) return;

            String partial = XinferenceProtocol.extractNullableContent(delta.get("content"));

            // 该部署（llama.cpp 引擎 + GGUF）在流式路径下会把回答全部塞进 reasoning_content，
            // content 恒为空。请求侧已关闭思考时不存在思考阶段，reasoning_content 承载的就是答案，
            // 因此直接当作正文输出，否则调用方（对话 UI）只能看到「深度思考」而正文为空。
            String reasoningContent = XinferenceProtocol.extractThinking(delta);
            if (partial == null && thinkingDisabled && reasoningContent != null) {
                partial = reasoningContent;
            }

            if (partial != null) {
                text.append(partial);
                try {
                    handler.onPartialResponse(partial);
                } catch (Throwable callbackError) {
                    fail(callbackError);
                    return;
                }
            }

            String partialThinking = returnThinking && !thinkingDisabled ? reasoningContent : null;
            if (partialThinking != null) {
                thinking.append(partialThinking);
                try {
                    handler.onPartialThinking(partialThinking);
                } catch (Throwable callbackError) {
                    fail(callbackError);
                    return;
                }
            }

            accumulateToolCalls(Json.array(delta.get("tool_calls")));
        }

        private void accumulateToolCalls(List<Object> toolCallDeltas) {
            if (toolCallDeltas == null) {
                return;
            }
            for (Object deltaValue : toolCallDeltas) {
                Map<String, Object> toolCallDelta = Json.object(deltaValue);
                if (toolCallDelta == null) {
                    continue;
                }
                boolean hasIndex = toolCallDelta.get("index") instanceof Number;
                int index =
                        hasIndex
                                ? ((Number) toolCallDelta.get("index")).intValue()
                                : fallbackToolCallIndex;
                ToolCallAccumulator accumulator = toolCallAccumulators.get(index);
                if (accumulator == null) {
                    accumulator = new ToolCallAccumulator();
                    toolCallAccumulators.put(index, accumulator);
                }
                String id = Json.string(toolCallDelta.get("id"));
                if (id != null && !id.isEmpty() && !id.equals(accumulator.id)) {
                    // 无 index 时，出现新 id 说明是下一个调用的开始
                    if (!hasIndex && accumulator.id != null) {
                        index = ++fallbackToolCallIndex;
                        accumulator = new ToolCallAccumulator();
                        toolCallAccumulators.put(index, accumulator);
                    }
                    accumulator.setId(id);
                }
                Map<String, Object> function = Json.object(toolCallDelta.get("function"));
                if (function == null) {
                    continue;
                }
                if (function.get("name") != null) {
                    accumulator.name.append(Json.string(function.get("name")));
                }
                if (function.get("arguments") != null) {
                    accumulator.arguments.append(Json.string(function.get("arguments")));
                }
            }
        }

        private void putMetadata(String key, Object value) {
            if (value != null) metadata.put(key, value);
        }

        private void complete() {
            if (terminated) return;
            terminated = true;
            List<ToolExecutionRequest> toolExecutionRequests = buildToolExecutionRequests();
            String thinkingText = thinking.length() == 0 ? null : thinking.toString();
            AiMessage aiMessage;
            if (toolExecutionRequests.isEmpty()) {
                aiMessage =
                        thinkingText == null
                                ? AiMessage.from(text.toString())
                                : AiMessage.builder()
                                        .text(text.toString())
                                        .thinking(thinkingText)
                                        .build();
            } else {
                aiMessage =
                        AiMessage.builder()
                                .text(text.length() == 0 ? null : text.toString())
                                .thinking(thinkingText)
                                .toolExecutionRequests(toolExecutionRequests)
                                .build();
            }
            ChatResponse.Builder response =
                    ChatResponse.builder()
                            .aiMessage(aiMessage)
                            .finishReason(finishReason)
                            .metadata(metadata);
            if (tokenUsage != null) {
                response.tokenUsage(tokenUsage);
            }
            try {
                handler.onCompleteResponse(response.build());
            } catch (Throwable ignored) {
                // 完成回调已无下游错误通道
            }
        }

        private List<ToolExecutionRequest> buildToolExecutionRequests() {
            ArrayList<ToolExecutionRequest> requests = new ArrayList<ToolExecutionRequest>();
            for (ToolCallAccumulator accumulator : toolCallAccumulators.values()) {
                if (accumulator.name.length() == 0) {
                    // 没有任何函数名的分片无法执行，直接跳过避免产出非法调用
                    continue;
                }
                requests.add(
                        ToolExecutionRequest.builder()
                                .id(accumulator.id)
                                .name(accumulator.name.toString())
                                .arguments(
                                        accumulator.arguments.length() == 0
                                                ? "{}"
                                                : accumulator.arguments.toString())
                                .build());
            }
            return requests;
        }

        private void fail(Throwable error) {
            if (terminated) return;
            terminated = true;
            try {
                handler.onError(error);
            } catch (Throwable ignored) {
                // 错误回调失败不再向上抛
            }
        }

        private static boolean isSuccessfulStatus(int statusCode) {
            return statusCode >= 200 && statusCode < 300;
        }

        /**
         * 读取缓存命中的输入 token，字段与 Chat Completions 一致。
         *
         * @param usage 原始 usage 对象
         * @return 缓存命中 token 数，缺失时为 0
         */
        private static long cachedTokens(Map<String, Object> usage) {
            Map<String, Object> details = Json.object(usage.get("prompt_tokens_details"));
            long cached = details == null ? 0L : Json.longValue(details.get("cached_tokens"), 0L);
            return Math.max(0L, cached);
        }

        /** 累积单个流式工具调用，合并 id / name / arguments 的增量片段。 */
        private static final class ToolCallAccumulator {
            private String id;
            private final StringBuilder name = new StringBuilder();
            private final StringBuilder arguments = new StringBuilder();

            private void setId(String id) {
                if (id != null && !id.isEmpty()) {
                    this.id = id;
                }
            }
        }
    }

    /** {@link XinferenceStreamingChatModel} 构建器。 */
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
         * 是否把思考内容（{@code reasoning_content}）透传给调用方。
         *
         * @param returnThinking {@code false} 时丢弃思考增量
         * @return this
         */
        public Builder returnThinking(boolean returnThinking) {
            this.returnThinking = returnThinking;
            return this;
        }

        /**
         * 请求侧关闭模型思考模式，同时下发 {@code chat_template_kwargs.enable_thinking=false} 与 {@code
         * reasoning_effort=off}。
         *
         * @param disableThinking {@code true} 关闭思考
         * @return this
         */
        public Builder disableThinking(boolean disableThinking) {
            this.disableThinking = Boolean.valueOf(disableThinking);
            return this;
        }

        /**
         * 显式指定 {@code reasoning_effort}。
         *
         * @param reasoningEffort {@code off/none/low/medium/high/xhigh}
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

        public XinferenceStreamingChatModel build() {
            return new XinferenceStreamingChatModel(this);
        }
    }
}
