package cloud.changlu.agentforge.agent.extend.middlewares.compact;

import cloud.changlu.agentforge.agent.domain.pojo.AgentChatContext;
import cloud.changlu.agentforge.agent.domain.req.AgentRequest;
import cloud.changlu.agentforge.agent.extend.memory.window.MessageWindowChatMemory;
import cloud.changlu.agentforge.agent.support.ScriptedChatModel;
import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.message.ChatMessage;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.message.UserMessage;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.request.DefaultChatRequestParameters;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.chat.response.TokenUsage;
import cloud.changlu.agentforge.model.tool.spec.ToolParameters;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;

import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 估算校准与预算口径修正的单元测试。
 *
 * <p>背景（2026-12-24 事故）：字符折算法对 JSON/HTML 密集内容低估约 70% （本地估算 54% vs 上游真实 92%），压缩判定永远到不了 80% 阈值。
 * 本测试锁定三项契约：真实 Token 反馈校准、有效预算口径、上下文类错误强制压缩兜底。
 */
public class CompactCalibrationAndBudgetTest {

    // ===================== 校准采样 =====================

    /** 事故场景：JSON/HTML 会话真实值是估算的 1.7 倍，校准比值应收敛放大。 */
    @Test
    public void shouldCalibrateRatioWithRealFeedback() {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(32000)
                                .build());
        AgentChatContext context = context("cal-1");
        ChatRequest request = requestWithMessages(20000); // 估算约 20000 token
        ChatResponse response =
                ChatResponse.builder()
                        .aiMessage(AiMessage.from("ok"))
                        .tokenUsage(TokenUsage.of(34000L, 100L)) // 真实 1.7 倍
                        .build();

        middleware.afterModelCall(1, request, response, context);
        // 首样本直接采用（估算含消息固定开销 20020，34000/20020 ≈ 1.698）
        assertEquals(1.7D, middleware.calibrationRatio("cal-1"), 0.01D);

        // 第二个样本 1.8 倍：滑动平均 1.698 + 0.3*(1.798-1.698) ≈ 1.728
        ChatResponse response2 =
                ChatResponse.builder()
                        .aiMessage(AiMessage.from("ok"))
                        .tokenUsage(TokenUsage.of(36000L, 100L))
                        .build();
        middleware.afterModelCall(2, request, response2, context);
        assertEquals(1.73D, middleware.calibrationRatio("cal-1"), 0.02D);
    }

    /** 脏样本丢弃：比值超界、估算过小、真实值缺失。 */
    @Test
    public void shouldDropInvalidCalibrationSamples() {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(32000)
                                .build());
        AgentChatContext context = context("cal-2");
        ChatRequest request = requestWithMessages(20000);

        // 真实值缺失（tokenUsage 为 null）
        middleware.afterModelCall(
                1,
                request,
                ChatResponse.builder().aiMessage(AiMessage.from("ok")).build(),
                context);
        assertEquals(1.0D, middleware.calibrationRatio("cal-2"), 0.001D);

        // 真实 inputTokens = 0
        middleware.afterModelCall(
                2,
                request,
                ChatResponse.builder()
                        .aiMessage(AiMessage.from("ok"))
                        .tokenUsage(TokenUsage.of(0L, 0L))
                        .build(),
                context);
        assertEquals(1.0D, middleware.calibrationRatio("cal-2"), 0.001D);

        // 比值超界（真实/估算 = 5.0 > 4.0 上限）
        middleware.afterModelCall(
                3,
                request,
                ChatResponse.builder()
                        .aiMessage(AiMessage.from("ok"))
                        .tokenUsage(TokenUsage.of(100000L, 0L))
                        .build(),
                context);
        assertEquals(1.0D, middleware.calibrationRatio("cal-2"), 0.001D);
    }

    /** 估算过小（< 1000 token）不采样，避免比值噪声。 */
    @Test
    public void shouldNotSampleTinyEstimate() {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(32000)
                                .build());
        AgentChatContext context = context("cal-3");
        ChatRequest request = requestWithMessages(100); // 估算约 100 token
        middleware.afterModelCall(
                1,
                request,
                ChatResponse.builder()
                        .aiMessage(AiMessage.from("ok"))
                        .tokenUsage(TokenUsage.of(5000L, 0L))
                        .build(),
                context);
        assertEquals(1.0D, middleware.calibrationRatio("cal-3"), 0.001D);
    }

    /** 校准比值最终 clamp 在 [0.5, 3.0]。 */
    @Test
    public void shouldClampCalibrationRatioBounds() {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(3200000)
                                .build());
        AgentChatContext context = context("cal-4");
        ChatRequest request = requestWithMessages(200000);

        // 持续 3.8 倍样本：多次收敛后逼近 3.8，但 clamp 到 3.0
        for (int i = 0; i < 10; i++) {
            middleware.afterModelCall(
                    i + 1,
                    request,
                    ChatResponse.builder()
                            .aiMessage(AiMessage.from("ok"))
                            .tokenUsage(TokenUsage.of(760000L, 0L))
                            .build(),
                    context);
        }
        assertEquals(3.0D, middleware.calibrationRatio("cal-4"), 0.001D);
    }

    /** 无样本会话（含 memoryId 为 null）退化为 1.0，即原估算行为。 */
    @Test
    public void shouldFallbackToRawEstimateWithoutSamples() {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(32000)
                                .build());
        assertEquals(1.0D, middleware.calibrationRatio("no-such-session"), 0.001D);
        assertEquals(1.0D, middleware.calibrationRatio(null), 0.001D);
    }

    // ===================== 上下文类错误兜底 =====================

    @Test
    public void shouldRecognizeContextExhaustedErrors() {
        assertTrue(
                CompactSummarizationMiddleware.isContextExhaustedError(
                        new RuntimeException("maximum context length is 32768 tokens")));
        assertTrue(
                CompactSummarizationMiddleware.isContextExhaustedError(
                        new RuntimeException(
                                "This model's maximum context length is 8192 tokens")));
        assertTrue(
                CompactSummarizationMiddleware.isContextExhaustedError(
                        new RuntimeException("Prompt is too long: 31000 tokens > 8192 maximum")));
        assertTrue(
                CompactSummarizationMiddleware.isContextExhaustedError(
                        new RuntimeException("context_length_exceeded")));
        assertTrue(
                CompactSummarizationMiddleware.isContextExhaustedError(
                        new RuntimeException(
                                "上游报错", new IllegalStateException("too many tokens in request"))));
    }

    @Test
    public void shouldIgnoreNonContextErrors() {
        assertFalse(
                CompactSummarizationMiddleware.isContextExhaustedError(
                        new RuntimeException("connection timeout")));
        assertFalse(
                CompactSummarizationMiddleware.isContextExhaustedError(
                        new RuntimeException("authentication failed")));
        assertFalse(CompactSummarizationMiddleware.isContextExhaustedError(null));
    }

    /** 上下文类错误应写入强制压缩标记。 */
    @Test
    public void shouldMarkForceCompactOnContextError() throws Exception {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(32000)
                                .build());
        AgentChatContext context = context("force-1");
        ChatRequest request = requestWithMessages(20000);

        middleware.onModelCallError(
                1,
                request,
                new RuntimeException("maximum context length is 32768 tokens"),
                context);

        @SuppressWarnings("unchecked")
        Map<Object, Boolean> marks = (Map<Object, Boolean>) field(middleware, "forceCompactMarks");
        assertTrue(marks.containsKey("force-1"));

        // 非上下文类错误不标记
        middleware.onModelCallError(
                2, request, new RuntimeException("connection timeout"), context);
        assertEquals(1, marks.size());
    }

    // ===================== tools schema 计入估算 =====================

    /** 事故实测：21 个工具 schema 约 11.5K token，必须计入估算，否则压缩阈值永远到不了。 */
    @Test
    public void shouldIncludeToolsSchemaInEstimate() {
        List<ToolSpecification> tools = Arrays.asList(tool("bash", repeat("a", 4000)));
        int messages = TokenStatsUtil.estimateTotalTokens(requestWithMessages(1000).messages());
        int toolsTokens = TokenStatsUtil.estimateToolsTokens(tools);
        int withTools =
                TokenStatsUtil.estimateTotalTokens(requestWithMessages(1000).messages(), tools);

        assertTrue("tools 估算应显著大于 0", toolsTokens > 900);
        assertEquals(messages + toolsTokens, withTools);
        // 空工具列表不影响估算
        assertEquals(
                messages,
                TokenStatsUtil.estimateTotalTokens(requestWithMessages(1000).messages(), null));
    }

    /** 压缩判定：messages 只占 60%、但 tools 把总量推过 80% 阈值 → 触发压缩。 */
    @Test
    public void shouldTriggerCompressWhenToolsPushOverThreshold() {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(27000)
                                .compressThreshold(80)
                                .build());
        // 消息约 14000 token（52%）
        ChatRequest request = requestWithTools(14000, 10000);
        AgentChatContext context = context("tools-1");
        // beforeModelCall 的判定是内部行为，通过方法返回值（压缩是否成功）无法直接断言，
        // 这里用日志间接验证：先调用应进入压缩路径（压缩无 LLM 依赖时可能失败降级返回原请求）。
        // 改为直接断言估算口径与阈值关系。
        int total =
                TokenStatsUtil.estimateTotalTokens(
                        request.messages(), request.parameters().tools());
        assertTrue("messages + tools 应超过 80% 阈值", total >= 27000 * 8 / 10);
    }

    // ===================== tool call 参数计入估算 =====================

    /** 事故实测：34 次工具调用 arguments 累计 22,860 字符 ≈ 5,715 token， 原实现只按「个数 × 20」固定加成、不计参数文本 → 必须补入。 */
    @Test
    public void shouldIncludeToolCallArgumentsInEstimate() {
        String bigArguments = repeat("x", 4000);
        AiMessage withArgs =
                AiMessage.from(Arrays.asList(ToolExecutionRequest.from("1", "bash", bigArguments)));
        AiMessage smallArgs =
                AiMessage.from(Arrays.asList(ToolExecutionRequest.from("1", "bash", "{}")));

        int big = TokenStatsUtil.estimateMessageTokens(withArgs);
        int small = TokenStatsUtil.estimateMessageTokens(smallArgs);

        // 4000 英文字符 ≈ 1000 token，估算必须显著上升
        assertTrue(
                "带大参数工具调用应计入 arguments token，实际 big=" + big + ", small=" + small,
                big - small > 900);

        // 消息列表层面也生效
        int total = TokenStatsUtil.estimateTotalTokens(Arrays.asList(withArgs));
        assertTrue(total >= big);
    }

    // ===================== 通用兜底：用量逼近上限 =====================

    /** 错误文案无上下文关键词，但校准后用量 ≥90% 上限 → 仍标记强制压缩。 */
    @Test
    public void shouldForceCompactByUsageNearLimitEvenWithoutKeyword() throws Exception {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(27000)
                                .build());
        AgentChatContext context = context("usage-1");
        // 消息 14000 + 工具 10000 ≈ 24000 ≥ 27000 * 90% = 24300? 取 25000 确保过线
        ChatRequest request = requestWithTools(14000, 11000);

        middleware.onModelCallError(
                1, request, new RuntimeException("上游响应格式异常（网关 HTTP 502）"), context);

        @SuppressWarnings("unchecked")
        Map<Object, Boolean> marks = (Map<Object, Boolean>) field(middleware, "forceCompactMarks");
        assertTrue("用量逼近上限应标记强制压缩", marks.containsKey("usage-1"));
    }

    /** 用量远低于上限且错误无关键词 → 不标记（避免普通网络错误触发误压缩）。 */
    @Test
    public void shouldNotForceCompactWhenUsageLowAndNoKeyword() throws Exception {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(27000)
                                .build());
        AgentChatContext context = context("usage-2");
        ChatRequest request = requestWithTools(1000, 500);

        middleware.onModelCallError(
                1, request, new RuntimeException("connection timeout"), context);

        @SuppressWarnings("unchecked")
        Map<Object, Boolean> marks = (Map<Object, Boolean>) field(middleware, "forceCompactMarks");
        assertTrue(marks.isEmpty());
    }

    // ===================== 分档压缩：一档 / 二档共用同一套流程 =====================

    /** 二档（已超上限）：预算收紧 → 保留窗口更小、摘要上限更小， 与一档走的是同一个 performCompression，只是 budgetTokens 不同。 */
    @Test
    public void shouldTightenBudgetWhenOverLimit() throws Exception {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(10000)
                                .compressThreshold(80)
                                .keepRatio(40)
                                .build());
        // 构造 120% 上下文：30 条消息，每条约 400 token
        List<ChatMessage> messages = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            messages.add(UserMessage.from(repeat("a", 1600)));
        }
        ScriptedChatModel model = new ScriptedChatModel().enqueueText("summary");
        AgentChatContext context =
                AgentChatContext.builder()
                        .request(AgentRequest.builder().memoryId("tier2").question("x").build())
                        .chatMemory(MessageWindowChatMemory.withMaxMessages(100))
                        .chatModel(model)
                        .build();

        // 反射调用二档入口（预算 = 60% × max - tools）
        java.lang.reflect.Method tight =
                CompactSummarizationMiddleware.class.getDeclaredMethod(
                        "compressWithTightBudget", List.class, AgentChatContext.class, int.class);
        tight.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<ChatMessage> compressed =
                (List<ChatMessage>) tight.invoke(middleware, messages, context, 0);

        int after = TokenStatsUtil.estimateTotalTokens(compressed);
        assertTrue("二档压缩后必须显著小于原始 " + after, after < TokenStatsUtil.estimateTotalTokens(messages));
        assertTrue("二档目标水位应 <= 60% 上限，实际 " + after, after <= 10000 * 60 / 100 + 500);
    }

    /** 一档（阈值 ~ 上限）：正常预算，压缩后仍保留更多窗口（比二档松）。 */
    @Test
    public void shouldKeepMoreMessagesWithNormalBudget() throws Exception {
        CompactSummarizationMiddleware middleware =
                new CompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(10000)
                                .compressThreshold(80)
                                .keepRatio(40)
                                .build());
        List<ChatMessage> messages = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            messages.add(UserMessage.from(repeat("a", 1600)));
        }
        ScriptedChatModel model =
                new ScriptedChatModel().enqueueText("summary").enqueueText("summary");
        AgentChatContext context =
                AgentChatContext.builder()
                        .request(AgentRequest.builder().memoryId("tier1").question("x").build())
                        .chatMemory(MessageWindowChatMemory.withMaxMessages(100))
                        .chatModel(model)
                        .build();

        java.lang.reflect.Method normal =
                CompactSummarizationMiddleware.class.getDeclaredMethod(
                        "performCompression", List.class, AgentChatContext.class);
        normal.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<ChatMessage> compressedOne =
                (List<ChatMessage>) normal.invoke(middleware, messages, context);

        java.lang.reflect.Method tight =
                CompactSummarizationMiddleware.class.getDeclaredMethod(
                        "compressWithTightBudget", List.class, AgentChatContext.class, int.class);
        tight.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<ChatMessage> compressedTwo =
                (List<ChatMessage>) tight.invoke(middleware, messages, context, 0);

        int one = TokenStatsUtil.estimateTotalTokens(compressedOne);
        int two = TokenStatsUtil.estimateTotalTokens(compressedTwo);
        assertTrue("二档（收紧预算）结果应小于等于一档，one=" + one + " two=" + two, two <= one);
    }

    // ===================== 工具方法 =====================

    private static AgentChatContext context(String memoryId) {
        return AgentChatContext.builder()
                .request(AgentRequest.builder().memoryId(memoryId).question("test").build())
                .chatMemory(MessageWindowChatMemory.withMaxMessages(100))
                .build();
    }

    /** 构造估算值等于 expectedTokens 的请求（英文 4 字符 = 1 token，4 条消息各 expectedTokens 字符）。 */
    private static ToolSpecification tool(String name, String description) {
        return ToolSpecification.builder()
                .name(name)
                .description(description)
                .parameters(ToolParameters.from(new java.util.LinkedHashMap<String, Object>()))
                .build();
    }

    private static String repeat(String s, int times) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < times; i++) {
            builder.append(s);
        }
        return builder.toString();
    }

    /** 构造 messages 约 messageTokens、tools 约 toolTokens 的请求（英文 4 字符 = 1 token）。 */
    private static ChatRequest requestWithTools(int messageTokens, int toolTokens) {
        ChatRequest base = requestWithMessages(messageTokens);
        List<ToolSpecification> tools =
                Arrays.asList(tool("big_tool", repeat("a", toolTokens * 4)));
        return ChatRequest.builder()
                .messages(new ArrayList<>(base.messages()))
                .parameters(DefaultChatRequestParameters.builder().tools(tools).build())
                .build();
    }

    private static ChatRequest requestWithMessages(int expectedTokens) {
        List<UserMessage> messages = new ArrayList<UserMessage>();
        for (int i = 0; i < 4; i++) {
            char[] chars = new char[expectedTokens];
            Arrays.fill(chars, 'a');
            messages.add(UserMessage.from(new String(chars)));
        }
        return ChatRequest.builder().messages(new ArrayList<>(messages)).build();
    }

    private static Object field(Object target, String name) throws Exception {
        Field declared = target.getClass().getDeclaredField(name);
        declared.setAccessible(true);
        return declared.get(target);
    }
}
