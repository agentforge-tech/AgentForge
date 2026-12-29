package cloud.changlu.agentforge.model.registry.models;

import cloud.changlu.agentforge.model.chat.ChatModel;
import cloud.changlu.agentforge.model.chat.StreamingChatModel;
import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.model.embedding.batching.BatchingEmbeddingModel;
import cloud.changlu.agentforge.model.openai.embedding.OpenAiEmbeddingModel;
import cloud.changlu.agentforge.model.registry.config.LlmBasicConfig;
import cloud.changlu.agentforge.model.registry.constant.LlmConstant;
import cloud.changlu.agentforge.model.xinference.chat.XinferenceChatModel;
import cloud.changlu.agentforge.model.xinference.chat.XinferenceStreamingChatModel;

import java.util.Properties;

/**
 * Xinference 模型构建。
 *
 * <p>Xinference 的 Chat 协议与 OpenAI 兼容，但推理控制存在差异：仅下发 {@code reasoning_effort} 无法在 llama.cpp
 * 引擎下关闭思考，必须同时下发 {@code chat_template_kwargs.enable_thinking=false}。因此这里不复用 {@link
 * OpenAiModel}，而是用专用 builder 把两个开关成对写入。
 *
 * <p>支持配置项：
 *
 * <ul>
 *   <li>{@code timeout}：连接/读取超时（秒）
 *   <li>{@code temperature} / {@code topP} / {@code maxTokens}：采样参数
 *   <li>{@code returnThinking}：是否把思考内容透传给调用方（默认 true）
 *   <li>{@code disableThinking}：是否在请求侧关闭思考（默认 false，保持服务端默认行为）
 *   <li>{@code reasoningEffort}：显式指定 {@code off/none/low/medium/high/xhigh}
 *   <li>{@code userAgent}：自定义客户端标识
 * </ul>
 *
 * @author changlu
 * @since 2026-12-22
 */
public class XinferenceModel extends BaseModel {

    @Override
    public ChatModel buildChatModel(LlmBasicConfig llmBasicConfig) {
        XinferenceChatModel.Builder builder =
                XinferenceChatModel.builder()
                        .baseUrl(llmBasicConfig.getUrl())
                        .modelName(llmBasicConfig.getModelName())
                        .apiKey(llmBasicConfig.getApiKey());

        configureCommonParams(builder, llmBasicConfig.getProps());

        return builder.build();
    }

    @Override
    public StreamingChatModel buildStreamChatModel(LlmBasicConfig llmBasicConfig) {
        XinferenceStreamingChatModel.Builder builder =
                XinferenceStreamingChatModel.builder()
                        .baseUrl(llmBasicConfig.getUrl())
                        .modelName(llmBasicConfig.getModelName())
                        .apiKey(llmBasicConfig.getApiKey());

        configureCommonParams(builder, llmBasicConfig.getProps());

        return builder.build();
    }

    /**
     * 构建 Xinference Embedding 模型。
     *
     * <p>Xinference 的 embedding 接口兼容 OpenAI /v1/embeddings。用户常直接填写 Xinference 根地址（如
     * http://172.16.10.163:9997），这里自动补齐 /v1，避免请求 404。
     */
    @Override
    public EmbeddingModel buildEmbeddingModel(LlmBasicConfig llmBasicConfig) {
        OpenAiEmbeddingModel.Builder builder =
                OpenAiEmbeddingModel.builder()
                        .baseUrl(normalizeEmbeddingBaseUrl(llmBasicConfig.getUrl()))
                        .modelName(llmBasicConfig.getModelName())
                        .apiKey(llmBasicConfig.getApiKey());
        Properties props = llmBasicConfig.getProps();
        int batchSize = BatchingEmbeddingModel.DEFAULT_BATCH_SIZE;
        if (props != null) {
            String timeout = props.getProperty(LlmConstant.TIMEOUT);
            if (isNotEmpty(timeout)) {
                int timeoutMillis = (int) (Long.parseLong(timeout.trim()) * 1000L);
                builder.connectTimeoutMillis(timeoutMillis);
                builder.readTimeoutMillis(timeoutMillis);
            }
            String userAgent = props.getProperty(LlmConstant.USER_AGENT);
            if (isNotEmpty(userAgent)) {
                builder.customHeader("User-Agent", userAgent.trim());
            }
            String dimensions = props.getProperty(LlmConstant.EMBEDDING_DIMENSIONS);
            if (isNotEmpty(dimensions)) {
                builder.dimensions(Integer.valueOf(Integer.parseInt(dimensions.trim())));
            }
            String batchSizeProp = props.getProperty(LlmConstant.EMBEDDING_BATCH_SIZE);
            if (isNotEmpty(batchSizeProp)) {
                int configured = Integer.parseInt(batchSizeProp.trim());
                if (configured > 0) {
                    batchSize = configured;
                }
            }
        }
        return new BatchingEmbeddingModel(builder.build(), batchSize);
    }

    /** 补齐 Xinference 的 OpenAI 兼容前缀 /v1，避免用户填写根地址时请求 404。 */
    static String normalizeEmbeddingBaseUrl(String url) {
        if (url == null || url.trim().isEmpty()) {
            return null;
        }
        String normalized = url.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.endsWith("/v1") || normalized.contains("/v1/")) {
            return normalized;
        }
        int schemeIndex = normalized.indexOf("://");
        int pathIndex = schemeIndex >= 0 ? normalized.indexOf('/', schemeIndex + 3) : -1;
        if (pathIndex < 0) {
            return normalized + "/v1";
        }
        return normalized;
    }

    private void configureCommonParams(XinferenceChatModel.Builder builder, Properties props) {
        if (props == null) {
            return;
        }
        applyTimeouts(props, builder::connectTimeoutMillis, builder::readTimeoutMillis);
        applySampling(
                props,
                builder::temperature,
                builder::topP,
                builder::maxTokens,
                builder::returnThinking,
                builder::disableThinking,
                builder::reasoningEffort);
        applyUserAgent(props, builder::customHeader);
    }

    private void configureCommonParams(
            XinferenceStreamingChatModel.Builder builder, Properties props) {
        if (props == null) {
            return;
        }
        applyTimeouts(props, builder::connectTimeoutMillis, builder::readTimeoutMillis);
        applySampling(
                props,
                builder::temperature,
                builder::topP,
                builder::maxTokens,
                builder::returnThinking,
                builder::disableThinking,
                builder::reasoningEffort);
        applyUserAgent(props, builder::customHeader);
    }

    private void applyTimeouts(Properties props, IntApplier connect, IntApplier read) {
        String timeout = props.getProperty(LlmConstant.TIMEOUT);
        if (!isNotEmpty(timeout)) {
            return;
        }
        int timeoutMillis = (int) (Long.parseLong(timeout.trim()) * 1000L);
        connect.apply(timeoutMillis);
        read.apply(timeoutMillis);
    }

    /**
     * 采样与推理参数：同步/流式共用，避免两份实现漂移。
     *
     * <p>{@code disableThinking} 缺省为 {@code null}（不下发），而不是 {@code false}：把 {@code
     * enable_thinking=true} 显式写给一个本身不支持该字段的服务端只会增加失败面。
     */
    private void applySampling(
            Properties props,
            ParamApplier<Double> temperature,
            ParamApplier<Double> topP,
            ParamApplier<Integer> maxTokens,
            ParamApplier<Boolean> returnThinking,
            ParamApplier<Boolean> disableThinking,
            ParamApplier<String> reasoningEffort) {

        String temperatureValue = props.getProperty(LlmConstant.TEMPERATURE);
        if (isNotEmpty(temperatureValue)) {
            temperature.apply(Double.valueOf(Double.parseDouble(temperatureValue.trim())));
        }

        String topPValue = props.getProperty(LlmConstant.TOP_P);
        if (isNotEmpty(topPValue)) {
            topP.apply(Double.valueOf(Double.parseDouble(topPValue.trim())));
        }

        String maxTokensValue = props.getProperty(LlmConstant.MAX_TOKENS);
        if (isNotEmpty(maxTokensValue)) {
            maxTokens.apply(Integer.valueOf(Integer.parseInt(maxTokensValue.trim())));
        }

        String returnThinkingValue = props.getProperty(LlmConstant.RETURN_THINKING);
        if (isNotEmpty(returnThinkingValue)) {
            returnThinking.apply(Boolean.valueOf(Boolean.parseBoolean(returnThinkingValue.trim())));
        }

        String disableThinkingValue = props.getProperty(LlmConstant.DISABLE_THINKING);
        if (isNotEmpty(disableThinkingValue)) {
            disableThinking.apply(
                    Boolean.valueOf(Boolean.parseBoolean(disableThinkingValue.trim())));
        }

        String reasoningEffortValue = props.getProperty(LlmConstant.REASONING_EFFORT);
        if (isNotEmpty(reasoningEffortValue)) {
            reasoningEffort.apply(reasoningEffortValue.trim());
        }
    }

    private void applyUserAgent(Properties props, HeaderApplier header) {
        String userAgent = props.getProperty(LlmConstant.USER_AGENT);
        if (isNotEmpty(userAgent)) {
            header.apply("User-Agent", userAgent.trim());
        }
    }

    @FunctionalInterface
    private interface ParamApplier<T> {
        void apply(T value);
    }

    @FunctionalInterface
    private interface IntApplier {
        void apply(int value);
    }

    @FunctionalInterface
    private interface HeaderApplier {
        void apply(String name, String value);
    }
}
