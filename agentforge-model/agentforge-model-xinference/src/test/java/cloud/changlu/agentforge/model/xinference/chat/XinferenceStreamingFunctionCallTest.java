package cloud.changlu.agentforge.model.xinference.chat;

import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.message.UserMessage;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.chat.response.FinishReason;
import cloud.changlu.agentforge.model.chat.response.StreamingChatResponseHandler;
import cloud.changlu.agentforge.model.http.HttpRequest;
import cloud.changlu.agentforge.model.http.HttpResponse;
import cloud.changlu.agentforge.model.http.HttpTransport;
import cloud.changlu.agentforge.model.http.StreamingHttpResponseHandler;
import cloud.changlu.agentforge.model.internal.json.Json;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 验证 Xinference 流式 {@code tool_calls} 分片按 index 合并为完整调用。
 *
 * <p>SSE 样本取自真实 Xinference（llama.cpp 引擎）的实测输出，包含并行双调用与 {@code choices=[]} 的 usage 尾帧。
 *
 * @author changlu
 * @since 2026-12-22
 */
public class XinferenceStreamingFunctionCallTest {

    @Test
    public void shouldMergeSingleStreamedToolCall() throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":null}}]}",
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"fSKG\",\"type\":\"function\",\"function\":{\"name\":\"get_weather\",\"arguments\":\"{\"}}]}}]}",
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\"\\\"city\\\":\"}}]}}]}",
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\"\\\"北京\\\"}\"}}]}}]}",
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"\"},\"finish_reason\":\"tool_calls\"}]}",
                        "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":185,\"completion_tokens\":63,\"total_tokens\":248}}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        model(transport)
                .chat(ChatRequest.builder().message(UserMessage.from("北京天气")).build(), handler);

        assertTrue(handler.await());
        assertNull(handler.error);
        ChatResponse response = handler.completeResponse;
        assertEquals(FinishReason.TOOL_EXECUTION, response.finishReason());

        assertEquals(1, response.aiMessage().toolExecutionRequests().size());
        ToolExecutionRequest request = response.aiMessage().toolExecutionRequests().get(0);
        assertEquals("fSKG", request.id());
        assertEquals("get_weather", request.name());
        assertEquals("{\"city\":\"北京\"}", request.arguments());

        // usage 必须来自尾部空 choices 帧
        assertEquals(185L, response.tokenUsage().inputTokens());
        assertEquals(63L, response.tokenUsage().outputTokens());
        assertEquals(248L, response.tokenUsage().totalTokens());
    }

    /** 真实实例上并行调用的 index 从 0 递增，且第二段 arguments 仍是增量拼接。 */
    @Test
    public void shouldMergeParallelStreamedToolCalls() throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"reasoning_content\":\"好的\"}}]}",
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_0\",\"type\":\"function\",\"function\":{\"name\":\"get_weather\",\"arguments\":\"{\"}}]}}]}",
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\"\\\"city\\\":\\\"北京\\\"}\"}}]}}]}",
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":1,\"id\":\"call_1\",\"type\":\"function\",\"function\":{\"name\":\"get_weather\",\"arguments\":\"{\"}}]}}]}",
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":1,\"function\":{\"arguments\":\"\\\"city\\\":\\\"上海\\\"}\"}}]}}]}",
                        "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"\"},\"finish_reason\":\"tool_calls\"}]}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        model(transport).chat("查北京和上海天气", handler);

        assertTrue(handler.await());
        List<ToolExecutionRequest> requests =
                handler.completeResponse.aiMessage().toolExecutionRequests();
        assertEquals(2, requests.size());
        assertEquals("call_0", requests.get(0).id());
        assertEquals("{\"city\":\"北京\"}", requests.get(0).arguments());
        assertEquals("call_1", requests.get(1).id());
        assertEquals("{\"city\":\"上海\"}", requests.get(1).arguments());

        // 思考增量应逐片回调，并在最终 AiMessage 上聚合
        assertEquals(Arrays.asList("好的"), handler.thinkingPartials);
        assertEquals("好的", handler.completeResponse.aiMessage().thinking());
    }

    @Test
    public void shouldMergeTextAndToolCallInSameStream() throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"delta\":{\"content\":\"正在\"}}]}",
                        "data: {\"choices\":[{\"delta\":{\"content\":\"查询\"}}]}",
                        "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_x\",\"function\":{\"name\":\"get_weather\",\"arguments\":\"{\\\"city\\\":\\\"北京\\\"}\"}}]}}]}",
                        "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"tool_calls\"}]}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        model(transport).chat("北京天气", handler);

        assertTrue(handler.await());
        assertEquals(Arrays.asList("正在", "查询"), handler.partials);
        assertEquals("正在查询", handler.completeResponse.aiMessage().text());
        assertEquals(1, handler.completeResponse.aiMessage().toolExecutionRequests().size());
    }

    /** 部分网关省略 index，此时依靠 id 变化切分新调用。 */
    @Test
    public void shouldHandleStreamedToolCallsWithoutIndex() throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"id\":\"call_n\",\"function\":{\"name\":\"get_weather\"}}]}}]}",
                        "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"function\":{\"arguments\":\"{\\\"a\\\":1}\"}}]}}]}",
                        "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"tool_calls\"}]}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        model(transport).chat("weather?", handler);

        assertTrue(handler.await());
        List<ToolExecutionRequest> requests =
                handler.completeResponse.aiMessage().toolExecutionRequests();
        assertEquals(1, requests.size());
        assertEquals("call_n", requests.get(0).id());
        assertEquals("get_weather", requests.get(0).name());
        assertEquals("{\"a\":1}", requests.get(0).arguments());
    }

    @Test
    public void shouldRequestUsageInStreamingPayload() throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"delta\":{\"content\":\"2\"},\"finish_reason\":\"stop\"}]}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        model(transport).chat("1+1", handler);

        assertTrue(handler.await());
        Map<String, Object> payload = Json.parseObject(transport.lastRequest.body());
        assertEquals(Boolean.TRUE, payload.get("stream"));
        assertEquals(Boolean.TRUE, Json.object(payload.get("stream_options")).get("include_usage"));
    }

    /** 未配置 disableThinking 时不得凭空写入思考开关，否则会打到不支持该字段的部署。 */
    @Test
    public void shouldNotSendThinkingParamsByDefault() throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"delta\":{\"content\":\"ok\"},\"finish_reason\":\"stop\"}]}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        model(transport).chat("hi", handler);

        assertTrue(handler.await());
        Map<String, Object> payload = Json.parseObject(transport.lastRequest.body());
        assertNull(payload.get("chat_template_kwargs"));
        assertNull(payload.get("reasoning_effort"));
    }

    @Test
    public void shouldSendThinkingDisabledInStreaming() throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"delta\":{\"content\":\"2\"},\"finish_reason\":\"stop\"}]}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        XinferenceStreamingChatModel.builder()
                .baseUrl("http://127.0.0.1:9997/v1")
                .modelName("m")
                .disableThinking(true)
                .httpTransport(transport)
                .build()
                .chat("1+1", handler);

        assertTrue(handler.await());
        Map<String, Object> payload = Json.parseObject(transport.lastRequest.body());
        assertEquals(
                Boolean.FALSE,
                Json.object(payload.get("chat_template_kwargs")).get("enable_thinking"));
        assertEquals("off", payload.get("reasoning_effort"));
    }

    @Test
    public void shouldSuppressThinkingDeltasWhenReturnThinkingDisabled()
            throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"思考\"}}]}",
                        "data: {\"choices\":[{\"delta\":{\"content\":\"2\"},\"finish_reason\":\"stop\"}]}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        XinferenceStreamingChatModel.builder()
                .baseUrl("http://127.0.0.1:9997/v1")
                .modelName("m")
                .returnThinking(false)
                .httpTransport(transport)
                .build()
                .chat("1+1", handler);

        assertTrue(handler.await());
        assertTrue(handler.thinkingPartials.isEmpty());
        assertNull(handler.completeResponse.aiMessage().thinking());
        assertEquals("2", handler.completeResponse.aiMessage().text());
    }

    @Test
    public void shouldReportErrorOnFailedStatus() throws InterruptedException {
        StreamingTransport transport =
                new StreamingTransport(
                        500,
                        "{\"detail\":\"[Errno 111] Connect call failed ('10.0.5.113', 30001)\"}");

        RecordingHandler handler = new RecordingHandler();
        model(transport).chat("hi", handler);

        assertTrue(handler.await());
        assertTrue(handler.error != null);
        assertNull(handler.completeResponse);
        assertTrue(handler.error.getMessage().contains("500"));
    }

    /** 关闭思考时，该部署的流式响应把答案放进 reasoning_content 且 content 恒为空。 必须把该增量路由到正文回调，否则对话界面只显示「深度思考」而正文空白。 */
    @Test
    public void shouldStreamReasoningAsTextWhenThinkingDisabled() throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"哈喽！\"}}]}",
                        "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"有什么可以帮你？\"}}]}",
                        "data: {\"choices\":[{\"delta\":{\"content\":\"\"},\"finish_reason\":\"stop\"}]}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        XinferenceStreamingChatModel.builder()
                .baseUrl("http://127.0.0.1:9997/v1")
                .modelName("m")
                .disableThinking(true)
                .httpTransport(transport)
                .build()
                .chat("哈喽", handler);

        assertTrue(handler.await());
        assertEquals(java.util.Arrays.asList("哈喽！", "有什么可以帮你？"), handler.partials);
        assertEquals("哈喽！有什么可以帮你？", handler.completeResponse.aiMessage().text());
        // 已作为正文输出，不应再进思考通道
        assertTrue(handler.thinkingPartials.isEmpty());
        assertNull(handler.completeResponse.aiMessage().thinking());
    }

    /** 未关闭思考时，reasoning 仍走思考通道，正文为空。 */
    @Test
    public void shouldKeepReasoningAsThinkingWhenThinkingEnabled() throws InterruptedException {
        StreamingTransport transport =
                StreamingTransport.success(
                        "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"思考中\"}}]}",
                        "data: {\"choices\":[{\"delta\":{\"content\":\"\"},\"finish_reason\":\"stop\"}]}",
                        "data: [DONE]");

        RecordingHandler handler = new RecordingHandler();
        model(transport).chat("hi", handler);

        assertTrue(handler.await());
        assertTrue(handler.partials.isEmpty());
        assertEquals(java.util.Arrays.asList("思考中"), handler.thinkingPartials);
    }

    // ==================== 辅助方法 ====================

    private static XinferenceStreamingChatModel model(HttpTransport transport) {
        return XinferenceStreamingChatModel.builder()
                .baseUrl("http://127.0.0.1:9997/v1")
                .modelName("Qwen3-xB-A3B")
                .httpTransport(transport)
                .build();
    }

    private static final class RecordingHandler implements StreamingChatResponseHandler {
        private final List<String> partials = new ArrayList<String>();
        private final List<String> thinkingPartials = new ArrayList<String>();
        private final CountDownLatch completion = new CountDownLatch(1);
        private volatile ChatResponse completeResponse;
        private volatile Throwable error;

        @Override
        public void onPartialResponse(String partialResponse) {
            partials.add(partialResponse);
        }

        @Override
        public void onPartialThinking(String partialThinking) {
            thinkingPartials.add(partialThinking);
        }

        @Override
        public void onCompleteResponse(ChatResponse completeResponse) {
            this.completeResponse = completeResponse;
            completion.countDown();
        }

        @Override
        public void onError(Throwable error) {
            this.error = error;
            completion.countDown();
        }

        private boolean await() throws InterruptedException {
            return completion.await(5, TimeUnit.SECONDS);
        }
    }

    private static final class StreamingTransport implements HttpTransport {
        private final int statusCode;
        private final List<String> lines;
        private HttpRequest lastRequest;

        private StreamingTransport(int statusCode, String body) {
            this.statusCode = statusCode;
            this.lines = Collections.singletonList(body);
        }

        private StreamingTransport(List<String> lines) {
            this.statusCode = 200;
            this.lines = lines;
        }

        private static StreamingTransport success(String... lines) {
            return new StreamingTransport(Arrays.asList(lines));
        }

        @Override
        public HttpResponse execute(HttpRequest request) {
            throw new UnsupportedOperationException("not used by streaming tests");
        }

        @Override
        public void executeStreaming(HttpRequest request, StreamingHttpResponseHandler handler) {
            this.lastRequest = request;
            handler.onOpen(statusCode, Collections.<String, List<String>>emptyMap());
            for (String line : lines) {
                handler.onLine(line);
            }
            handler.onComplete();
        }
    }
}
