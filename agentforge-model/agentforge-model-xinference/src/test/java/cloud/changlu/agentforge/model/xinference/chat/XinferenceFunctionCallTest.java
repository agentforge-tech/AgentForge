package cloud.changlu.agentforge.model.xinference.chat;

import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionResultMessage;
import cloud.changlu.agentforge.model.chat.message.UserMessage;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.request.DefaultChatRequestParameters;
import cloud.changlu.agentforge.model.chat.request.ToolChoice;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.chat.response.FinishReason;
import cloud.changlu.agentforge.model.http.HttpRequest;
import cloud.changlu.agentforge.model.http.HttpResponse;
import cloud.changlu.agentforge.model.http.HttpTransport;
import cloud.changlu.agentforge.model.internal.json.Json;
import cloud.changlu.agentforge.model.tool.spec.ToolParameters;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 验证 Xinference 非流式响应中的 {@code tool_calls} 解析、请求侧工具序列化与 tool 结果回流。
 *
 * <p>响应样本取自真实 Xinference（llama.cpp 引擎 + GGUF 模型）的实测返回。
 *
 * @author changlu
 * @since 2026-12-22
 */
public class XinferenceFunctionCallTest {

    @Test
    public void shouldParseSingleToolCall() {
        CapturingTransport transport =
                new CapturingTransport(
                        "{\"id\":\"chatcmpl-1\",\"object\":\"chat.completion\",\"created\":1797944640,"
                                + "\"model\":\"Qwen3-xB-A3B\",\"system_fingerprint\":\"b13007\","
                                + "\"choices\":[{\"index\":0,\"finish_reason\":\"tool_calls\","
                                + "\"message\":{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":["
                                + "{\"type\":\"function\",\"id\":\"t3LyClcPdfzD0MFfPJESqrlKHAbKeIoE\","
                                + "\"function\":{\"name\":\"get_weather\","
                                + "\"arguments\":\"{\\\"city\\\":\\\"北京\\\",\\\"unit\\\":\\\"celsius\\\"}\"}}]}}],"
                                + "\"usage\":{\"prompt_tokens\":203,\"completion_tokens\":39,\"total_tokens\":242,"
                                + "\"prompt_tokens_details\":{\"cached_tokens\":0}}}");

        ChatResponse response =
                model(transport)
                        .chat(
                                ChatRequest.builder()
                                        .message(UserMessage.from("北京现在天气怎么样？"))
                                        .parameters(toolRequestParameters())
                                        .build());

        AiMessage aiMessage = response.aiMessage();
        assertTrue(aiMessage.hasToolExecutionRequests());
        assertEquals(1, aiMessage.toolExecutionRequests().size());

        ToolExecutionRequest request = aiMessage.toolExecutionRequests().get(0);
        // 真实 Xinference 的 tool_call id 不带 call_ 前缀，必须原样保留才能与 tool 结果对齐
        assertEquals("t3LyClcPdfzD0MFfPJESqrlKHAbKeIoE", request.id());
        assertEquals("get_weather", request.name());
        assertEquals("{\"city\":\"北京\",\"unit\":\"celsius\"}", request.arguments());

        assertEquals(FinishReason.TOOL_EXECUTION, response.finishReason());
        // 仅有工具调用时文本保持 null，避免下游把空串当作有效内容
        assertNull(aiMessage.text());
        assertEquals(203L, response.tokenUsage().inputTokens());
        assertEquals(39L, response.tokenUsage().outputTokens());
        assertEquals("b13007", response.metadata().get("systemFingerprint"));
    }

    @Test
    public void shouldParseMultipleToolCalls() {
        CapturingTransport transport =
                new CapturingTransport(
                        "{\"choices\":[{\"finish_reason\":\"tool_calls\",\"message\":"
                                + "{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":["
                                + "{\"type\":\"function\",\"id\":\"call_a\",\"function\":"
                                + "{\"name\":\"get_weather\",\"arguments\":\"{\\\"city\\\":\\\"北京\\\"}\"}},"
                                + "{\"type\":\"function\",\"id\":\"call_b\",\"function\":"
                                + "{\"name\":\"get_weather\",\"arguments\":\"{\\\"city\\\":\\\"上海\\\"}\"}}]}}]}");

        ChatResponse response =
                model(transport)
                        .chat(
                                ChatRequest.builder()
                                        .message(UserMessage.from("查北京和上海天气"))
                                        .parameters(toolRequestParameters())
                                        .build());

        List<ToolExecutionRequest> requests = response.aiMessage().toolExecutionRequests();
        assertEquals(2, requests.size());
        assertEquals("call_a", requests.get(0).id());
        assertEquals("{\"city\":\"北京\"}", requests.get(0).arguments());
        assertEquals("call_b", requests.get(1).id());
        assertEquals("{\"city\":\"上海\"}", requests.get(1).arguments());
    }

    @Test
    public void shouldSerializeToolsAndToolChoice() {
        CapturingTransport transport = new CapturingTransport(stopResponse("好的"));

        model(transport)
                .chat(
                        ChatRequest.builder()
                                .message(UserMessage.from("hi"))
                                .parameters(toolRequestParameters())
                                .build());

        Map<String, Object> payload = Json.parseObject(transport.lastRequest.body());
        List<Object> tools = Json.array(payload.get("tools"));
        assertEquals(1, tools.size());

        Map<String, Object> tool = Json.object(tools.get(0));
        assertEquals("function", tool.get("type"));
        Map<String, Object> function = Json.object(tool.get("function"));
        assertEquals("get_weather", function.get("name"));
        assertEquals("查询指定城市的实时天气", function.get("description"));

        Map<String, Object> schema = Json.object(function.get("parameters"));
        assertEquals("object", schema.get("type"));
        assertTrue(Json.object(schema.get("properties")).containsKey("city"));

        assertEquals("auto", payload.get("tool_choice"));
        // 非流式请求不能带 stream 字段
        assertNull(payload.get("stream"));
    }

    @Test
    public void shouldSerializeSpecificToolChoice() {
        CapturingTransport transport = new CapturingTransport(stopResponse("ok"));

        DefaultChatRequestParameters parameters =
                DefaultChatRequestParameters.builder()
                        .tools(Collections.singletonList(weatherTool()))
                        .toolChoice(ToolChoice.SPECIFIC)
                        .toolChoiceName("get_weather")
                        .build();

        model(transport)
                .chat(
                        ChatRequest.builder()
                                .message(UserMessage.from("hi"))
                                .parameters(parameters)
                                .build());

        Map<String, Object> payload = Json.parseObject(transport.lastRequest.body());
        Map<String, Object> toolChoice = Json.object(payload.get("tool_choice"));
        assertEquals("function", toolChoice.get("type"));
        assertEquals("get_weather", Json.object(toolChoice.get("function")).get("name"));
    }

    @Test
    public void shouldReplayAssistantToolCallsAndToolResult() {
        CapturingTransport transport = new CapturingTransport(stopResponse("北京晴，26 度。"));

        AiMessage assistantWithToolCall =
                AiMessage.builder()
                        .toolExecutionRequests(
                                Collections.singletonList(
                                        ToolExecutionRequest.builder()
                                                .id("call_abc")
                                                .name("get_weather")
                                                .arguments("{\"city\":\"北京\"}")
                                                .build()))
                        .build();

        model(transport)
                .chat(
                        ChatRequest.builder()
                                .messages(
                                        Arrays.asList(
                                                UserMessage.from("北京天气？"),
                                                assistantWithToolCall,
                                                new ToolExecutionResultMessage(
                                                        "call_abc", "get_weather", "晴，26 度")))
                                .build());

        List<Object> messages =
                Json.array(Json.parseObject(transport.lastRequest.body()).get("messages"));
        assertEquals(3, messages.size());

        Map<String, Object> assistantMessage = Json.object(messages.get(1));
        assertEquals("assistant", assistantMessage.get("role"));
        Map<String, Object> replayCall =
                Json.object(Json.array(assistantMessage.get("tool_calls")).get(0));
        assertEquals("call_abc", replayCall.get("id"));
        assertEquals("function", replayCall.get("type"));
        assertEquals("get_weather", Json.object(replayCall.get("function")).get("name"));

        Map<String, Object> toolMessage = Json.object(messages.get(2));
        assertEquals("tool", toolMessage.get("role"));
        assertEquals("call_abc", toolMessage.get("tool_call_id"));
        assertEquals("晴，26 度", toolMessage.get("content"));
    }

    @Test
    public void shouldKeepEmptyArgumentsParsableInReplay() {
        CapturingTransport transport = new CapturingTransport(stopResponse("ok"));

        AiMessage assistantWithEmptyArgs =
                AiMessage.builder()
                        .toolExecutionRequests(
                                Collections.singletonList(
                                        ToolExecutionRequest.builder()
                                                .id("call_empty")
                                                .name("ping")
                                                .build()))
                        .build();

        model(transport)
                .chat(
                        ChatRequest.builder()
                                .messages(
                                        Arrays.asList(
                                                UserMessage.from("hi"), assistantWithEmptyArgs))
                                .build());

        List<Object> messages =
                Json.array(Json.parseObject(transport.lastRequest.body()).get("messages"));
        Map<String, Object> replayed = Json.object(messages.get(1));
        Map<String, Object> call = Json.object(Json.array(replayed.get("tool_calls")).get(0));
        // arguments 缺失时补成 {}，避免服务端解析到 null
        assertEquals("{}", Json.object(call.get("function")).get("arguments"));
    }

    @Test
    public void shouldSendThinkingDisabledViaChatTemplateKwargs() {
        CapturingTransport transport = new CapturingTransport(stopResponse("2"));

        XinferenceChatModel.builder()
                .baseUrl("http://127.0.0.1:9997/v1")
                .modelName("Qwen3-xB-A3B")
                .disableThinking(true)
                .httpTransport(transport)
                .build()
                .chat(ChatRequest.builder().message(UserMessage.from("1+1=?")).build());

        Map<String, Object> payload = Json.parseObject(transport.lastRequest.body());
        Map<String, Object> templateKwargs = Json.object(payload.get("chat_template_kwargs"));
        // 实测 llama.cpp 引擎下 enable_thinking 才是真正的开关
        assertEquals(Boolean.FALSE, templateKwargs.get("enable_thinking"));
        assertEquals("off", payload.get("reasoning_effort"));
    }

    @Test
    public void shouldNotSendThinkingParamsByDefault() {
        CapturingTransport transport = new CapturingTransport(stopResponse("ok"));

        model(transport).chat(ChatRequest.builder().message(UserMessage.from("hi")).build());

        Map<String, Object> payload = Json.parseObject(transport.lastRequest.body());
        assertNull(payload.get("chat_template_kwargs"));
        assertNull(payload.get("reasoning_effort"));
    }

    @Test
    public void shouldPreferCustomParameterOverThinkingDefault() {
        CapturingTransport transport = new CapturingTransport(stopResponse("ok"));

        XinferenceChatModel.builder()
                .baseUrl("http://127.0.0.1:9997/v1")
                .modelName("m")
                .disableThinking(true)
                .customParameter("reasoning_effort", "high")
                .httpTransport(transport)
                .build()
                .chat(ChatRequest.builder().message(UserMessage.from("hi")).build());

        Map<String, Object> payload = Json.parseObject(transport.lastRequest.body());
        assertEquals("high", payload.get("reasoning_effort"));
    }

    @Test
    public void shouldReturnThinkingContent() {
        CapturingTransport transport =
                new CapturingTransport(
                        "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":"
                                + "{\"role\":\"assistant\",\"content\":\"2\","
                                + "\"reasoning_content\":\"用户问 1+1，直接答数字。\"}}]}");

        ChatResponse response =
                model(transport)
                        .chat(ChatRequest.builder().message(UserMessage.from("1+1")).build());

        assertEquals("用户问 1+1，直接答数字。", response.aiMessage().thinking());
        assertEquals("2", response.aiMessage().text());
        assertEquals(FinishReason.STOP, response.finishReason());
    }

    @Test
    public void shouldDropThinkingWhenReturnThinkingDisabled() {
        CapturingTransport transport =
                new CapturingTransport(
                        "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":"
                                + "{\"role\":\"assistant\",\"content\":\"2\","
                                + "\"reasoning_content\":\"思考中\"}}]}");

        ChatResponse response =
                XinferenceChatModel.builder()
                        .baseUrl("http://127.0.0.1:9997/v1")
                        .modelName("m")
                        .returnThinking(false)
                        .httpTransport(transport)
                        .build()
                        .chat(ChatRequest.builder().message(UserMessage.from("1+1")).build());

        assertNull(response.aiMessage().thinking());
    }

    @Test
    public void shouldKeepEmptyStringForPlainTextResponse() {
        CapturingTransport transport =
                new CapturingTransport(
                        "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":"
                                + "{\"role\":\"assistant\",\"content\":\"\"}}]}");

        ChatResponse response =
                model(transport)
                        .chat(ChatRequest.builder().message(UserMessage.from("hi")).build());

        // 纯文本响应保留空串语义（与既有 OpenAI 适配器一致）
        assertEquals("", response.aiMessage().text());
        assertFalse(response.aiMessage().hasToolExecutionRequests());
    }

    @Test
    public void shouldSendBearerTokenWhenApiKeyConfigured() {
        CapturingTransport transport = new CapturingTransport(stopResponse("ok"));

        XinferenceChatModel.builder()
                .baseUrl("http://127.0.0.1:9997/v1/")
                .modelName("m")
                .apiKey("xf-test-key")
                .httpTransport(transport)
                .build()
                .chat(ChatRequest.builder().message(UserMessage.from("hi")).build());

        // 尾部斜杠需要被裁剪，避免出现 //chat/completions
        assertEquals("http://127.0.0.1:9997/v1/chat/completions", transport.lastRequest.url());
        assertEquals("Bearer xf-test-key", transport.lastRequest.headers().get("Authorization"));
    }

    @Test
    public void shouldFailWithModelExceptionOnHttpError() {
        CapturingTransport transport =
                new CapturingTransport(
                        500,
                        "{\"detail\":\"[Errno 111] Connect call failed ('10.0.5.113', 30001)\"}");

        try {
            model(transport).chat(ChatRequest.builder().message(UserMessage.from("hi")).build());
            throw new AssertionError("expected ModelException");
        } catch (cloud.changlu.agentforge.model.exception.ModelException e) {
            assertEquals(Integer.valueOf(500), e.statusCode());
            assertTrue(e.responseBody().contains("Connect call failed"));
        }
    }

    /** 关闭思考时，该部署仍可能把答案写进 reasoning_content、正文留空。 此时必须把 reasoning 回填为正文，否则调用方只能看到思考而正文为空。 */
    @Test
    public void shouldUseReasoningAsTextWhenThinkingDisabled() {
        CapturingTransport transport =
                new CapturingTransport(
                        "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":"
                                + "{\"role\":\"assistant\",\"content\":\"\","
                                + "\"reasoning_content\":\"哈喽！有什么我可以帮你的吗？\"}}]}");

        ChatResponse response =
                XinferenceChatModel.builder()
                        .baseUrl("http://127.0.0.1:9997/v1")
                        .modelName("m")
                        .disableThinking(true)
                        .httpTransport(transport)
                        .build()
                        .chat(ChatRequest.builder().message(UserMessage.from("哈喽")).build());

        assertEquals("哈喽！有什么我可以帮你的吗？", response.aiMessage().text());
        // 正文已回填，思考通道不应重复透出同一段内容
        assertNull(response.aiMessage().thinking());
    }

    /** 未关闭思考时保持原语义：reasoning_content 是思考，正文依旧为空。 */
    @Test
    public void shouldNotTreatReasoningAsTextWhenThinkingEnabled() {
        CapturingTransport transport =
                new CapturingTransport(
                        "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":"
                                + "{\"role\":\"assistant\",\"content\":\"\","
                                + "\"reasoning_content\":\"思考过程\"}}]}");

        ChatResponse response =
                model(transport)
                        .chat(ChatRequest.builder().message(UserMessage.from("hi")).build());

        assertEquals("", response.aiMessage().text());
        assertEquals("思考过程", response.aiMessage().thinking());
    }

    // ==================== 辅助方法 ====================

    private static XinferenceChatModel model(HttpTransport transport) {
        return XinferenceChatModel.builder()
                .baseUrl("http://127.0.0.1:9997/v1")
                .modelName("Qwen3-xB-A3B")
                .httpTransport(transport)
                .build();
    }

    private static DefaultChatRequestParameters toolRequestParameters() {
        return DefaultChatRequestParameters.builder()
                .tools(Collections.singletonList(weatherTool()))
                .toolChoice(ToolChoice.AUTO)
                .build();
    }

    private static ToolSpecification weatherTool() {
        return ToolSpecification.builder()
                .name("get_weather")
                .description("查询指定城市的实时天气")
                .parameters(
                        ToolParameters.builder()
                                .addProperty("city", "string", "城市名", true)
                                .addProperty("unit", "string", "温度单位", false)
                                .build())
                .build();
    }

    private static String stopResponse(String text) {
        return "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":"
                + "{\"role\":\"assistant\",\"content\":\""
                + text
                + "\"}}],\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":1,\"total_tokens\":2}}";
    }

    /** 记录最后一次请求并返回固定响应的传输层。 */
    private static final class CapturingTransport implements HttpTransport {
        private final int statusCode;
        private final String body;
        private HttpRequest lastRequest;

        private CapturingTransport(String body) {
            this(200, body);
        }

        private CapturingTransport(int statusCode, String body) {
            this.statusCode = statusCode;
            this.body = body;
        }

        @Override
        public HttpResponse execute(HttpRequest request) {
            this.lastRequest = request;
            return new HttpResponse(statusCode, body);
        }
    }
}
