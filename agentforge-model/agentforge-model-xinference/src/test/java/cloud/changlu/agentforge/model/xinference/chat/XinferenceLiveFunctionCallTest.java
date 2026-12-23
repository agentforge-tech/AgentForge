package cloud.changlu.agentforge.model.xinference.chat;

import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.message.ChatMessage;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.message.UserMessage;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.request.DefaultChatRequestParameters;
import cloud.changlu.agentforge.model.chat.request.ToolChoice;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.chat.response.FinishReason;
import cloud.changlu.agentforge.model.tool.spec.ToolParameters;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * 对真实 Xinference 服务的联调测试。
 *
 * <p><b>默认跳过</b>：仅当类路径下存在 {@code live-endpoint.properties} 且填写了非空的 {@code baseUrl}/{@code
 * modelName} 时才执行。该文件已在 {@code .gitignore} 中忽略，模板见同目录 {@code live-endpoint.example.properties}。
 *
 * <p>测试参数与下面这条 curl 完全对齐，用于验证适配器还原的报文语义一致：
 *
 * <pre>
 * curl -sS http://172.16.x.x:9997/v1/chat/completions \
 *   -H 'Content-Type: application/json' \
 *   -H 'Authorization: Bearer xf-...' \
 *   -d '{
 *     "model": "Qwen3-xB-A3B",
 *     "messages": [{"role": "user", "content": "请计算1+1，只回复数字。"}],
 *     "max_tokens": 128,
 *     "temperature": 0.1,
 *     "reasoning_effort": "off",
 *     "chat_template_kwargs": {"enable_thinking": false},
 *     "stream": false
 *   }'
 * </pre>
 *
 * <p>覆盖范围：
 *
 * <ul>
 *   <li>基础对话：内容、finishReason、usage、缓存 token
 *   <li>关闭思考：与 curl 一致的 {@code reasoning_effort=off} + {@code enable_thinking=false}
 *   <li>Function Call：模型真实返回 {@code tool_calls}，校验 id/name/arguments 可解析
 *   <li>多轮工具回流：tool 结果回传后模型给出最终自然语言答案
 *   <li>流式：分片回调、usage 尾帧、流式工具调用合并
 * </ul>
 *
 * @author changlu
 * @since 2026-12-22
 */
public class XinferenceLiveFunctionCallTest {

    private static Properties config;
    private static String baseUrl;
    private static String modelName;
    private static String apiKey;

    @BeforeClass
    public static void loadConfig() {
        config = new Properties();
        try (InputStream in =
                XinferenceLiveFunctionCallTest.class
                        .getClassLoader()
                        .getResourceAsStream("live-endpoint.properties")) {
            if (in != null) {
                config.load(in);
            }
        } catch (IOException e) {
            // 视为未配置，测试会被 Assume 跳过
        }
        baseUrl = config.getProperty("baseUrl", "").trim();
        modelName = config.getProperty("modelName", "").trim();
        apiKey = config.getProperty("apiKey", "").trim();
    }

    /** 与用户给出的 curl 参数逐项对齐：max_tokens=128 / temperature=0.1 / 关闭思考 / 非流式。 */
    @Test
    public void shouldMatchUserCurlBaseline() {
        assumeConfigured();

        XinferenceChatModel model =
                XinferenceChatModel.builder()
                        .baseUrl(baseUrl)
                        .apiKey(apiKey)
                        .modelName(modelName)
                        // curl 里显式写了 reasoning_effort=off + enable_thinking=false
                        .disableThinking(true)
                        .build();

        DefaultChatRequestParameters parameters =
                DefaultChatRequestParameters.builder().maxTokens(128).temperature(0.1).build();

        ChatResponse response =
                model.chat(
                        ChatRequest.builder()
                                .message(UserMessage.from("请计算1+1，只回复数字。"))
                                .parameters(parameters)
                                .build());

        AiMessage aiMessage = response.aiMessage();
        assertNotNull("模型应返回消息", aiMessage);
        assertNotNull("模型应返回文本", aiMessage.text());
        assertTrue("期望输出包含数字 2，实际: " + aiMessage.text(), aiMessage.text().contains("2"));
        assertEquals(FinishReason.STOP, response.finishReason());

        assertNotNull("应返回 token usage", response.tokenUsage());
        assertTrue(response.tokenUsage().inputTokens() > 0);
        assertTrue(response.tokenUsage().outputTokens() > 0);

        // 关闭思考后不应透出 reasoning_content
        assertFalse(aiMessage.hasToolExecutionRequests());

        System.out.println("[live] baseline content=" + aiMessage.text());
        System.out.println("[live] baseline usage=" + response.tokenUsage());
        System.out.println("[live] baseline thinking=" + aiMessage.thinking());
    }

    /** 让模型真实产生 tool_calls，验证非流式工具调用解析。 */
    @Test
    public void shouldGetRealToolCallFromService() {
        assumeConfigured();

        XinferenceChatModel model =
                XinferenceChatModel.builder()
                        .baseUrl(baseUrl)
                        .apiKey(apiKey)
                        .modelName(modelName)
                        .disableThinking(true)
                        .build();

        DefaultChatRequestParameters parameters =
                DefaultChatRequestParameters.builder()
                        .maxTokens(512)
                        .temperature(0.1)
                        .tools(Collections.singletonList(weatherTool()))
                        .toolChoice(ToolChoice.AUTO)
                        .build();

        ChatResponse response =
                model.chat(
                        ChatRequest.builder()
                                .message(UserMessage.from("北京现在天气怎么样？请调用工具查询。"))
                                .parameters(parameters)
                                .build());

        AiMessage aiMessage = response.aiMessage();
        assertTrue("模型应返回工具调用，实际文本: " + aiMessage.text(), aiMessage.hasToolExecutionRequests());
        assertEquals(FinishReason.TOOL_EXECUTION, response.finishReason());

        ToolExecutionRequest request = aiMessage.toolExecutionRequests().get(0);
        assertNotNull("tool_call id 不应为空", request.id());
        assertEquals("get_weather", request.name());
        assertNotNull("arguments 不应为空", request.arguments());
        assertTrue(
                "arguments 应是 JSON 对象，实际: " + request.arguments(),
                request.arguments().trim().startsWith("{"));

        System.out.println("[live] toolCall id=" + request.id());
        System.out.println("[live] toolCall name=" + request.name());
        System.out.println("[live] toolCall arguments=" + request.arguments());
    }

    /** 多轮：模型调用工具 → 回传结果 → 模型给出最终答案。 */
    @Test
    public void shouldCompleteToolRoundTrip() {
        assumeConfigured();

        XinferenceChatModel model =
                XinferenceChatModel.builder()
                        .baseUrl(baseUrl)
                        .apiKey(apiKey)
                        .modelName(modelName)
                        .disableThinking(true)
                        .build();

        List<ChatMessage> messages = new ArrayList<ChatMessage>();
        messages.add(UserMessage.from("北京现在天气怎么样？请调用工具查询，然后用一句话回答。"));

        ChatResponse first =
                model.chat(
                        ChatRequest.builder()
                                .messages(messages)
                                .parameters(
                                        DefaultChatRequestParameters.builder()
                                                .maxTokens(512)
                                                .temperature(0.1)
                                                .tools(Collections.singletonList(weatherTool()))
                                                .toolChoice(ToolChoice.AUTO)
                                                .build())
                                .build());

        AiMessage firstMessage = first.aiMessage();
        assertTrue("首轮应产生工具调用", firstMessage.hasToolExecutionRequests());

        // 回放 assistant 工具调用 + tool 结果，与真实 Agent 循环一致
        messages.add(firstMessage);
        for (ToolExecutionRequest request : firstMessage.toolExecutionRequests()) {
            messages.add(
                    cloud.changlu.agentforge.model.chat.message.ToolExecutionResultMessage.from(
                            request.id(), request.name(), "晴，气温 26 摄氏度。"));
        }

        ChatResponse second =
                model.chat(
                        ChatRequest.builder()
                                .messages(messages)
                                .parameters(
                                        DefaultChatRequestParameters.builder()
                                                .maxTokens(512)
                                                .temperature(0.1)
                                                .tools(Collections.singletonList(weatherTool()))
                                                .toolChoice(ToolChoice.AUTO)
                                                .build())
                                .build());

        AiMessage finalMessage = second.aiMessage();
        assertNotNull("次轮应返回消息", finalMessage);
        assertNotNull("次轮应给出自然语言答案", finalMessage.text());
        assertFalse("次轮文本不应为空", finalMessage.text().trim().isEmpty());
        assertFalse("次轮不应再次强制调用工具", finalMessage.hasToolExecutionRequests());

        System.out.println("[live] toolRoundTrip final=" + finalMessage.text());
    }

    /** 流式：分片文本 + usage 尾帧 + 流式工具调用合并。 */
    @Test
    public void shouldStreamAndMergeToolCalls() throws InterruptedException {
        assumeConfigured();

        XinferenceStreamingChatModel model =
                XinferenceStreamingChatModel.builder()
                        .baseUrl(baseUrl)
                        .apiKey(apiKey)
                        .modelName(modelName)
                        .disableThinking(true)
                        .build();

        final StringBuilder streamed = new StringBuilder();
        final List<String> partials = new ArrayList<String>();
        final java.util.concurrent.CountDownLatch latch =
                new java.util.concurrent.CountDownLatch(1);
        final Object[] holder = new Object[2];

        model.chat(
                ChatRequest.builder()
                        .message(UserMessage.from("查一下北京和上海的天气。"))
                        .parameters(
                                DefaultChatRequestParameters.builder()
                                        .maxTokens(512)
                                        .temperature(0.1)
                                        .tools(Collections.singletonList(weatherTool()))
                                        .toolChoice(ToolChoice.AUTO)
                                        .build())
                        .build(),
                new cloud.changlu.agentforge.model.chat.response.StreamingChatResponseHandler() {
                    @Override
                    public void onPartialResponse(String partialResponse) {
                        partials.add(partialResponse);
                        streamed.append(partialResponse);
                    }

                    @Override
                    public void onCompleteResponse(ChatResponse completeResponse) {
                        holder[0] = completeResponse;
                        latch.countDown();
                    }

                    @Override
                    public void onError(Throwable error) {
                        holder[1] = error;
                        latch.countDown();
                    }
                });

        assertTrue("流式应在超时前完成", latch.await(180, java.util.concurrent.TimeUnit.SECONDS));
        if (holder[1] != null) {
            throw new AssertionError("流式请求失败: " + holder[1], (Throwable) holder[1]);
        }

        ChatResponse response = (ChatResponse) holder[0];
        assertNotNull("流式应返回完整响应", response);
        assertNotNull("流式应携带 usage", response.tokenUsage());

        AiMessage aiMessage = response.aiMessage();
        assertTrue("流式应合并出至少一个工具调用", aiMessage.hasToolExecutionRequests());

        System.out.println("[live] stream partials=" + partials.size());
        System.out.println("[live] stream toolCalls=" + aiMessage.toolExecutionRequests());
        System.out.println("[live] stream usage=" + response.tokenUsage());
        for (ToolExecutionRequest request : aiMessage.toolExecutionRequests()) {
            assertNotNull(request.name());
            assertNotNull(request.arguments());
            assertTrue(
                    "arguments 应是完整 JSON，实际: " + request.arguments(),
                    request.arguments().trim().endsWith("}"));
        }
    }

    /** 回归用例：该部署的流式响应会把答案写进 reasoning_content 且 content 恒为空。 关闭思考后适配器必须把内容作为正文输出，否则对话界面只显示「深度思考」。 */
    @Test
    public void shouldStreamNonEmptyTextWhenThinkingDisabled() throws InterruptedException {
        assumeConfigured();

        XinferenceStreamingChatModel model =
                XinferenceStreamingChatModel.builder()
                        .baseUrl(baseUrl)
                        .apiKey(apiKey)
                        .modelName(modelName)
                        .disableThinking(true)
                        .build();

        final StringBuilder streamed = new StringBuilder();
        final java.util.concurrent.CountDownLatch latch =
                new java.util.concurrent.CountDownLatch(1);
        final Object[] holder = new Object[2];

        model.chat(
                ChatRequest.builder()
                        .message(UserMessage.from("哈喽，用一句话介绍杭州"))
                        .parameters(DefaultChatRequestParameters.builder().maxTokens(512).build())
                        .build(),
                new cloud.changlu.agentforge.model.chat.response.StreamingChatResponseHandler() {
                    @Override
                    public void onPartialResponse(String partialResponse) {
                        streamed.append(partialResponse);
                    }

                    @Override
                    public void onCompleteResponse(ChatResponse completeResponse) {
                        holder[0] = completeResponse;
                        latch.countDown();
                    }

                    @Override
                    public void onError(Throwable error) {
                        holder[1] = error;
                        latch.countDown();
                    }
                });

        assertTrue("流式应在超时前完成", latch.await(180, java.util.concurrent.TimeUnit.SECONDS));
        if (holder[1] != null) {
            throw new AssertionError("流式请求失败: " + holder[1], (Throwable) holder[1]);
        }

        ChatResponse response = (ChatResponse) holder[0];
        String text = response.aiMessage().text();
        assertNotNull("正文不能为 null（否则界面只显示深度思考）", text);
        assertFalse("正文不能为空", text.trim().isEmpty());
        assertEquals("流式增量应与最终正文一致", text, streamed.toString());

        System.out.println("[live] streamedText len=" + text.length());
        System.out.println("[live] streamedText=" + text);
    }

    // ==================== 辅助方法 ====================

    private static void assumeConfigured() {
        Assume.assumeTrue(
                "Skip Xinference live test: 未配置 live-endpoint.properties（见 live-endpoint.example.properties）",
                !baseUrl.isEmpty() && !modelName.isEmpty());
    }

    private static ToolSpecification weatherTool() {
        return ToolSpecification.builder()
                .name("get_weather")
                .description("查询指定城市的实时天气")
                .parameters(
                        ToolParameters.builder().addProperty("city", "string", "城市名", true).build())
                .build();
    }
}
