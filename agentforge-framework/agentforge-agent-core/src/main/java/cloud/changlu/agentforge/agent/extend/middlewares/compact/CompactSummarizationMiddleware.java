package cloud.changlu.agentforge.agent.extend.middlewares.compact;

import cloud.changlu.agentforge.agent.component.memory.ChatMemory;
import cloud.changlu.agentforge.agent.component.middleware.IAgentMiddleware;
import cloud.changlu.agentforge.agent.domain.pojo.AgentChatContext;
import cloud.changlu.agentforge.agent.extend.middlewares.compact.domain.CompactEvent;
import cloud.changlu.agentforge.agent.extend.middlewares.compact.domain.CompactTrigger;
import cloud.changlu.agentforge.model.chat.ChatModel;
import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.message.ChatMessage;
import cloud.changlu.agentforge.model.chat.message.ChatMessageType;
import cloud.changlu.agentforge.model.chat.message.SystemMessage;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionResultMessage;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public class CompactSummarizationMiddleware implements IAgentMiddleware, CompactLifecycleHook {

    private static final Logger logger =
            Logger.getLogger(CompactSummarizationMiddleware.class.getName());

    private static final int MIN_TOOL_RESULT_TOKENS = 100;
    private static final String SUMMARY_MARKER = "[AgentForge Context Summary]";

    // ===================== 估算校准（真实 Token 反馈闭环） =====================
    // 为什么需要校准：TokenStatsUtil 用「字符折算」启发式估算（不依赖具体分词器），
    // 对 JSON/HTML 等结构化密集内容会系统性低估（实测低估约 70%，本地 54% vs 上游真实 92%），
    // 对纯中文反而略高估。失真会让 80% 压缩阈值永远到不了，会话最终撞上游上下文上限而持续失败。
    // 解决思路：每轮模型调用完成后，用「上游返回的真实 inputTokens ÷ 本轮估算值」得到样本比值，
    // 按会话滑动收敛，下一轮判定时用「估算值 × 校准比值」作为有效判定值。
    // 说明：校准样本只用来修正「下一轮」的估算（本轮调用前无法拿到本轮真实值），
    // 因此不违背「估算必须保守、不能用本次真实值判断本次」的原则。

    /** 滑动平均系数：新样本对校准比值的权重（0.3 → 约 3~5 轮收敛，抗单轮抖动）。 */
    private static final double CALIBRATION_SAMPLE_ALPHA = 0.3D;

    /** 校准比值下限：防止估算被压得过低而永远触发不了压缩（最多缩小一半）。 */
    private static final double CALIBRATION_RATIO_MIN = 0.5D;

    /** 校准比值上限：防止脏样本把估算放大过度、每轮都压缩导致会话记忆被反复摘要。 */
    private static final double CALIBRATION_RATIO_MAX = 3.0D;

    /** 样本比值有效区间下限：低于此值视为协议口径异常 / 脏数据，丢弃不参与收敛。 */
    private static final double SAMPLE_RATIO_MIN = 0.25D;

    /** 样本比值有效区间上限：高于此值视为脏数据（如多模态/缓存口径差异），丢弃不参与收敛。 */
    private static final double SAMPLE_RATIO_MAX = 4.0D;

    /** 估算值过小时分母噪声大（如首轮 200 token），不采样，避免比值抖动。 */
    private static final int MIN_SAMPLE_ESTIMATE_TOKENS = 1000;

    /** 二级压缩（硬裁剪）后的目标水位（%）：上下文已超上限时，摘要压缩后仍需把水位压回该值以下， 否则下一轮必然再次超限（摘要本身可能很长、最近窗口本身就很大）。 */
    private static final int HARD_TRIM_TARGET_PERCENT = 60;

    /**
     * 通用兜底阈值（%）:模型调用失败时，若校准后的上下文已占满该百分比，即使错误文案里 没有「context length」等特征词，也视为疑似上下文过载，强制压缩一次。
     * 背景：部分上游超限时只返回泛化错误（如 "The chat completion request failed..."）， 被归为「上游响应格式异常」，关键词兜底恒为
     * false，需要用量信号兜底。
     */
    private static final int FORCE_COMPACT_USAGE_PERCENT = 90;

    /** 上下文耗尽类错误特征词（大小写不敏感匹配，覆盖主流厂商报错文案与流内报错）。 */
    private static final String[] CONTEXT_EXHAUSTED_MARKERS = {
        "context length", "context_length", "maximum context", "context window",
        "too many tokens", "token limit", "prompt is too long", "input too long"
    };

    /**
     * 按 memoryId 分片的校准状态：滑动收敛的「真实 inputTokens ÷ 估算值」比值。
     *
     * <p>会话级隔离：不同会话内容构成不同（JSON/HTML 密集 vs 纯文本），比值互相独立。 内存级缓存：服务重启后重新学习（无样本时退化 ratio=1.0，即原估算行为）。
     */
    private final Map<Object, Calibration> calibrations =
            new ConcurrentHashMap<Object, Calibration>();

    /**
     * 被标记需要强制压缩的会话（上下文/用量类错误触发）。
     *
     * <p>消费即清除（beforeModelCall 里 remove）：保证每次失败只触发一次强制压缩， 不会出现「压缩 → 仍失败 → 再压缩」的无限循环。
     */
    private final Map<Object, Boolean> forceCompactMarks = new ConcurrentHashMap<Object, Boolean>();

    private static final String SUMMARY_PROMPT =
            "You are the context compressor for an Agent. Compress the given conversation\n"
                    + "history into a structured working summary that the Agent can use to continue\n"
                    + "the task in later steps.\n"
                    + "\n"
                    + "Extract information along the following dimensions:\n"
                    + "1. Goal: what the user wants to accomplish, the scope, and success criteria;\n"
                    + "2. State: how far the task has progressed, what is done, and what comes next;\n"
                    + "3. Facts: confirmed key entities, parameters, identifiers, and data locations;\n"
                    + "4. Decisions: important decisions and their rationale, including rejected options;\n"
                    + "5. Results: key conclusions and artifacts from tool calls; do not copy large raw outputs;\n"
                    + "6. Open items: unresolved issues, blockers, risks, and items awaiting confirmation;\n"
                    + "7. Constraints: explicit preferences, prohibitions, and change requests from the user.\n"
                    + "\n"
                    + "Requirements:\n"
                    + "- Use only the provided history; do not speculate or add information that is not present;\n"
                    + "- Keep it concise for simple tasks; for complex tasks, preserve subtasks, status,\n"
                    + "  and dependencies under \"Current State\";\n"
                    + "- Omit greetings, repetitive content, and irrelevant details;\n"
                    + "- If an old summary exists, merge it with older history instead of stacking it;\n"
                    + "- Strictly use the following fixed structure, and write \"None\" for empty fields:\n"
                    + "\n"
                    + "[AgentForge Context Summary]\n"
                    + "Goal: ...\n"
                    + "Current State: ...\n"
                    + "Confirmed Facts: ...\n"
                    + "Key Decisions: ...\n"
                    + "Tool Conclusions: ...\n"
                    + "Open Items: ...\n"
                    + "Constraints: ...\n"
                    + "Next Action: ...";

    private final CompactConfig config;

    public CompactSummarizationMiddleware() {
        this(CompactConfig.defaultConfig());
    }

    public CompactSummarizationMiddleware(CompactConfig config) {
        this.config = config == null ? CompactConfig.defaultConfig() : config;
    }

    @Override
    public ChatRequest beforeModelCall(
            int currentStep, ChatRequest chatRequest, AgentChatContext chatContext) {
        if (chatRequest == null) {
            return null;
        }
        List<ChatMessage> messages = chatRequest.messages();
        if (messages == null || messages.isEmpty()) {
            return chatRequest;
        }

        TokenStatsUtil.TokenStats stats =
                TokenStatsUtil.calculate(messages, config.getMaxContextTokens());
        // 判定口径 = messages + tools schema：tools 定义（name + description + parameters JSON Schema）
        // 也是发给模型的输入 token，实测 21 个工具约占 11.5K token（占 32K 上下文三分之一）。
        // 只算 messages 会系统性低估、压缩阈值永远到不了（估算 52% vs 网关 96% 的根因）。
        int toolsTokens = estimateRequestToolsTokens(chatRequest);
        int messageTokens = stats.getTotalTokens();
        int rawEstimate = messageTokens + toolsTokens;
        Object memoryId = chatContext == null ? null : chatContext.getMemoryId();
        // 校准后的判定值 = 原始估算（messages + tools）× 校准比值（滑动收敛）。
        // 无样本时 ratio=1.0，退化为原估算行为（保证老会话/重启后行为不变）。
        // 设计取舍：输出预留、system 扩展、分词器密度差等残余偏差会被校准比值吸收，
        // 因此不需要新增任何配置参数（结构缺块由「计入 tools」解决，密度差由校准解决）。
        double ratio = calibrationRatio(memoryId);
        int effectiveTokens = (int) (rawEstimate * ratio);
        boolean forced = forceCompactMarks.remove(memoryId) != null;

        logger.info(
                "compact token stats, step: "
                        + currentStep
                        + ", estimate: "
                        + rawEstimate
                        + " (messages "
                        + messageTokens
                        + " + tools "
                        + toolsTokens
                        + ")"
                        + ", ratio: "
                        + String.format("%.2f", ratio)
                        + ", effective: "
                        + effectiveTokens
                        + "/"
                        + config.getMaxContextTokens()
                        + ", usage: "
                        + String.format(
                                "%.1f",
                                config.getMaxContextTokens() <= 0
                                        ? 0D
                                        : (double) effectiveTokens
                                                / config.getMaxContextTokens()
                                                * 100D)
                        + "%"
                        + (forced ? ", forced" : ""));

        if (!forced
                && !TokenStatsUtil.needCompress(
                        effectiveTokens,
                        config.getMaxContextTokens(),
                        config.getCompressThreshold())) {
            return chatRequest;
        }

        // ===================== 压缩分档策略 =====================
        // 两档走的是「同一套压缩流程」（performCompression / truncateByCategory），
        // 唯一区别是「预算基数（budgetTokens）」，没有第二套算法。
        //
        // 两档对照表（与设计文档 7.2 节一致）：
        //
        //  | 维度          | 一档（过阈值）                        | 二档（超上限 / 失败兜底）
        // |
        //
        // |---------------|---------------------------------------|----------------------------------------------------|
        //  | 触发条件      | compressThreshold% <= usage < 100%    | usage >= maxContextTokens 或 forced
        // 标记           |
        //  | 调用          | performCompression(messages, ctx)     |
        // compressWithTightBudget(messages, ctx, toolsTokens)|
        //  | 预算基数      | maxContextTokens                      | maxContextTokens × 60% −
        // toolsTokens               |
        //  | 保留窗口      | keepRatio%(40%) × 预算                | 同公式，但预算只有 60% → 窗口更小
        //  |
        //  | 摘要输入裁剪  | truncateByCategory（30%/50% × 预算）  | 同一方法，预算收紧后上限同步变小                   |
        //  | 摘要输出上限  | 30% × 预算                            | 同一公式，随预算收紧
        //   |
        //  | 行为          | 保留 system + 最近窗口，其余摘要      | 同上流程，但窗口与摘要都按更紧预算收缩              |
        //
        // 一档（过阈值，请求还能正常发出去）：
        //   策略：正常预算 performCompression(messages, ctx) —— 保留 system + 最近 keepRatio%
        //         窗口原文，早期历史交给 LLM 生成摘要。
        //   why ：此时请求仍能发给模型，有预算做「保真压缩」，只需把水位降回阈值以下，
        //         不需要额外裁剪，语义完整度优先。
        //
        // 二档（已超上限，请求发出去必然失败）：
        //   策略：compressWithTightBudget → 同一个 performCompression，只是预算基数收紧到
        //         maxContextTokens × HARD_TRIM_TARGET_PERCENT(60)% − toolsTokens。
        //         注意：不是「丢弃老消息」——简单丢弃会丢失任务上下文（做过什么、还剩什么），
        //         必须走同一套「窗口保留 + 历史摘要」，才能在压下去的同时保住长期语义。
        //   why ：若按一档预算压，压完水位可能仍在 100% 以上（当前已 120% 时尤甚）
        //         → 下一轮立刻再次超限 → 反复压缩；收紧预算一次压进安全区（≤60%）。
        //   why 扣 tools：预算须给 tools schema 留位置，否则压完 messages + tools 又超限。
        //
        // 边界：压缩后仍未压到目标水位，只记录日志不再二次压缩（避免压缩死循环），
        //       由后续 onModelCallError 兜底与上游返回结果决定最终行为。
        // =======================================================

        // 二档判定：上下文已超上限（含失败兜底标记 forced 的情况，视为潜在超限）。
        boolean overLimit =
                forced
                        || (config.getMaxContextTokens() > 0
                                && effectiveTokens >= config.getMaxContextTokens());

        logger.info(
                "compact triggered, step: "
                        + currentStep
                        + (forced ? " (forced: context exhausted error)" : "")
                        + ", tier: "
                        + (overLimit
                                ? "2 (over limit, tight budget compress)"
                                : "1 (over threshold, normal compress)")
                        + ", effectiveTokens: "
                        + effectiveTokens
                        + "/"
                        + config.getMaxContextTokens()
                        + ", rawEstimate: "
                        + rawEstimate
                        + ", ratio: "
                        + String.format("%.2f", ratio)
                        + ", usage: "
                        + String.format(
                                "%.1f",
                                config.getMaxContextTokens() <= 0
                                        ? 0D
                                        : (double) effectiveTokens
                                                / config.getMaxContextTokens()
                                                * 100D)
                        + "%");

        long startTime = System.currentTimeMillis();
        invokeBeforeCompact(
                currentStep,
                CompactTrigger.MODEL_CALL,
                messages.size(),
                stats.getTotalTokens(),
                chatContext);
        try {
            // 一档：正常预算压缩；二档（已超上限）：同一套压缩、预算收紧（见上方分档策略）。
            List<ChatMessage> compressed =
                    overLimit
                            ? compressWithTightBudget(messages, chatContext, toolsTokens)
                            : performCompression(messages, chatContext);
            replaceMemory(chatContext.getChatMemory(), compressed);

            long durationMs = System.currentTimeMillis() - startTime;
            int compressedTokens = TokenStatsUtil.estimateTotalTokens(compressed);
            // 压缩后上下文构成完全变化（大体积历史消息被一条摘要替换，JSON/文本占比失稳），
            // 旧校准比值失效，清除后从下一次调用的真实 usage 重新学习。
            if (memoryId != null) {
                calibrations.remove(memoryId);
            }
            logger.info(
                    "compact completed, step: "
                            + currentStep
                            + ", messages: "
                            + messages.size()
                            + " -> "
                            + compressed.size()
                            + ", tokens: "
                            + compressedTokens
                            + "/"
                            + config.getMaxContextTokens()
                            + ", usage: "
                            + String.format(
                                    "%.1f",
                                    (double) compressedTokens / config.getMaxContextTokens() * 100)
                            + "%, duration: "
                            + durationMs
                            + "ms");

            completeCompact(
                    CompactEvent.success(
                            chatContext == null ? null : chatContext.getMemoryId(),
                            currentStep,
                            CompactTrigger.MODEL_CALL,
                            durationMs,
                            messages.size(),
                            compressed.size(),
                            stats.getTotalTokens(),
                            compressedTokens,
                            config.getMaxContextTokens()),
                    chatContext);

            return ChatRequest.builder()
                    .messages(compressed)
                    .parameters(chatRequest.parameters())
                    .build();
        } catch (Exception exception) {
            long durationMs = System.currentTimeMillis() - startTime;
            completeCompact(
                    CompactEvent.failure(
                            chatContext == null ? null : chatContext.getMemoryId(),
                            currentStep,
                            CompactTrigger.MODEL_CALL,
                            durationMs,
                            messages.size(),
                            stats.getTotalTokens(),
                            config.getMaxContextTokens(),
                            exception.getMessage() == null
                                    ? exception.getClass().getSimpleName()
                                    : exception.getMessage()),
                    chatContext);
            logger.log(
                    Level.WARNING,
                    "compact failed, keep original request, step: " + currentStep,
                    exception);
            return chatRequest;
        }
    }

    // ===================== 真实 Token 反馈采样 ===================== //

    /**
     * 模型调用完成后采样校准：{@code 真实 inputTokens ÷ 本次估算值}。
     *
     * <p>采样口径必须与 {@link #beforeModelCall} 的判定口径一致（messages + tools）： 真实 inputTokens 包含 tools
     * schema，若估算只算 messages，比值会被虚高（实测 ~1.64）， 导致校准后用量远超真实，压缩过早触发。
     *
     * <p>样本约束：估算值过小（&lt;{@value #MIN_SAMPLE_ESTIMATE_TOKENS}，分母噪声大）、 真实值缺失（&le;0，协议失败/流式中断不返回
     * usage）、比值超界 （&lt;{@value #SAMPLE_RATIO_MIN} 或 &gt;{@value #SAMPLE_RATIO_MAX}，脏数据/协议口径异常）
     * 均丢弃。首个有效样本直接采用；后续按 &alpha;={@value #CALIBRATION_SAMPLE_ALPHA} 滑动平均收敛； 最终 clamp 到 [{@value
     * #CALIBRATION_RATIO_MIN}, {@value #CALIBRATION_RATIO_MAX}]。
     */
    @Override
    public ChatResponse afterModelCall(
            int currentStep,
            ChatRequest chatRequest,
            ChatResponse chatResponse,
            AgentChatContext chatContext) {
        try {
            if (chatRequest == null || chatResponse == null || chatContext == null) {
                return chatResponse;
            }
            Object memoryId = chatContext.getMemoryId();
            if (memoryId == null) {
                return chatResponse;
            }
            if (chatResponse.tokenUsage() == null || chatResponse.tokenUsage().inputTokens() <= 0) {
                return chatResponse;
            }
            // 采样口径必须与 beforeModelCall 判定口径一致（messages + tools），
            // 否则比值会虚高（真实值含 tools，估算不含 tools 时比值被放大 ~1.8 倍）。
            int estimate =
                    TokenStatsUtil.estimateTotalTokens(
                            chatRequest.messages(), requestTools(chatRequest));
            if (estimate < MIN_SAMPLE_ESTIMATE_TOKENS) {
                return chatResponse;
            }
            double sampleRatio = (double) chatResponse.tokenUsage().inputTokens() / estimate;
            if (sampleRatio < SAMPLE_RATIO_MIN || sampleRatio > SAMPLE_RATIO_MAX) {
                logger.fine(
                        "calibration sample dropped, step: "
                                + currentStep
                                + ", ratio: "
                                + String.format("%.2f", sampleRatio));
                return chatResponse;
            }
            Calibration current = calibrations.get(memoryId);
            double merged =
                    current == null
                            ? sampleRatio
                            : current.ratio
                                    + CALIBRATION_SAMPLE_ALPHA * (sampleRatio - current.ratio);
            calibrations.put(memoryId, new Calibration(merged));
            logger.fine(
                    "calibration sample, step: "
                            + currentStep
                            + ", real: "
                            + chatResponse.tokenUsage().inputTokens()
                            + ", estimate: "
                            + estimate
                            + ", ratio -> "
                            + String.format("%.2f", calibrations.get(memoryId).ratio));
        } catch (Exception exception) {
            logger.log(Level.FINE, "calibration sample failed", exception);
        }
        return chatResponse;
    }

    // ===================== 上下文类错误兜底 ===================== //

    /**
     * 模型调用失败兜底（双信号）：满足任一信号即标记该会话强制压缩， 下一次 {@link #beforeModelCall} 无视阈值直接执行，打破「失败 → 全量重发 → 再失败」死循环。
     *
     * <ul>
     *   <li>信号 A（关键词）：错误信息或原因链命中上下文耗尽特征词（覆盖多数厂商标准报错）；
     *   <li>信号 B（用量，通用兜底）：错误文案无特征词（例如上游只报泛化错误）， 但校准后上下文用量已 &ge; {@value
     *       #FORCE_COMPACT_USAGE_PERCENT}% 上限。
     * </ul>
     */
    @Override
    public void onModelCallError(
            int currentStep,
            ChatRequest chatRequest,
            Throwable error,
            AgentChatContext chatContext) {
        if (error == null || chatContext == null || chatContext.getMemoryId() == null) {
            return;
        }
        Object memoryId = chatContext.getMemoryId();
        boolean keywordHit = isContextExhaustedError(error);
        // 通用兜底：错误文案匹配不到上下文特征时（上游只报泛化错误、被归类为
        // 「上游响应格式异常」/ HTTP 502），若校准后用量已逼近上限，同样标记强制压缩。
        boolean usageNearLimit = isUsageNearLimit(chatRequest, memoryId);
        if (!keywordHit && !usageNearLimit) {
            return;
        }
        forceCompactMarks.put(memoryId, Boolean.TRUE);
        logger.warning(
                "context exhausted error detected, mark force compact, step: "
                        + currentStep
                        + ", memoryId: "
                        + memoryId
                        + ", byKeyword: "
                        + keywordHit
                        + ", byUsage: "
                        + usageNearLimit
                        + ", error: "
                        + error.getMessage());
    }

    /**
     * 校准后的上下文用量是否已逼近上限（&ge; {@value #FORCE_COMPACT_USAGE_PERCENT}%）。
     *
     * <p>用与 {@link #beforeModelCall} 完全一致的口径（messages + tools，再乘校准比值）计算，
     * 保证「失败时判定的用量」与「压缩前判定的用量」是同一把尺子。 若上下文上限未知（maxContextTokens &le; 0）或无消息，返回 false 不误触发。
     */
    private boolean isUsageNearLimit(ChatRequest chatRequest, Object memoryId) {
        if (chatRequest == null
                || chatRequest.messages() == null
                || chatRequest.messages().isEmpty()) {
            return false;
        }
        int max = config.getMaxContextTokens();
        if (max <= 0) {
            return false;
        }
        int rawEstimate =
                TokenStatsUtil.estimateTotalTokens(
                        chatRequest.messages(), requestTools(chatRequest));
        int effective = (int) (rawEstimate * calibrationRatio(memoryId));
        return (long) effective * 100L >= (long) max * FORCE_COMPACT_USAGE_PERCENT;
    }

    /** 判定错误是否呈上下文耗尽特征：遍历消息与原因链做大小写不敏感匹配。 */
    static boolean isContextExhaustedError(Throwable error) {
        Throwable current = error;
        int depth = 0;
        while (current != null && depth < 5) {
            String message = current.getMessage();
            if (message != null) {
                String lower = message.toLowerCase(java.util.Locale.ROOT);
                for (String marker : CONTEXT_EXHAUSTED_MARKERS) {
                    if (lower.contains(marker)) {
                        return true;
                    }
                }
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }

    /**
     * 从请求参数中取工具声明；无参数或无工具时返回 null。
     *
     * <p>工具列表来自 {@code chatRequest.parameters().tools()}（框架层每轮请求都会带上当前可用工具），
     * 因此无需应用层传参——应用层换了工具集，估算自动跟着变。
     */
    private static List<ToolSpecification> requestTools(ChatRequest chatRequest) {
        if (chatRequest == null || chatRequest.parameters() == null) {
            return null;
        }
        List<ToolSpecification> tools = chatRequest.parameters().tools();
        return tools == null || tools.isEmpty() ? null : tools;
    }

    /** 估算本次请求 tools schema 的 token 开销；无工具时为 0。 */
    private static int estimateRequestToolsTokens(ChatRequest chatRequest) {
        return TokenStatsUtil.estimateToolsTokens(requestTools(chatRequest));
    }

    /**
     * 当前会话的校准比值（真实 ÷ 估算）；无样本时为 1.0（退化为原估算行为）。
     *
     * <p>包内可见：单测直接断言比值收敛行为。
     */
    double calibrationRatio(Object memoryId) {
        if (memoryId == null) {
            return 1.0D;
        }
        Calibration calibration = calibrations.get(memoryId);
        return calibration == null ? 1.0D : calibration.ratio;
    }

    private void invokeBeforeCompact(
            int currentStep,
            CompactTrigger trigger,
            int beforeMessages,
            int beforeTokens,
            AgentChatContext chatContext) {
        try {
            beforeCompact(
                    currentStep,
                    trigger,
                    beforeMessages,
                    beforeTokens,
                    config.getMaxContextTokens(),
                    chatContext);
        } catch (Exception exception) {
            logger.log(Level.WARNING, "before compact hook failed", exception);
        }
    }

    private void completeCompact(CompactEvent event, AgentChatContext chatContext) {
        try {
            afterCompact(event, chatContext);
        } catch (Exception exception) {
            logger.log(Level.WARNING, "after compact hook failed", exception);
        }
    }

    @Override
    public String afterToolExecution(
            ToolExecutionRequest toolRequest, String toolResult, AgentChatContext chatContext) {
        if (toolRequest == null || toolResult == null || chatContext == null) {
            return toolResult;
        }

        ChatMemory chatMemory = chatContext.getChatMemory();
        if (chatMemory == null) {
            return toolResult;
        }
        List<ChatMessage> currentMessages = new ArrayList<ChatMessage>(chatMemory.messages());
        currentMessages.add(
                new ToolExecutionResultMessage(toolRequest.id(), toolRequest.name(), toolResult));

        if (!TokenStatsUtil.needCompress(
                currentMessages, config.getMaxContextTokens(), config.getCompressThreshold())) {
            return toolResult;
        }

        int currentTotalTokens = TokenStatsUtil.estimateTotalTokens(currentMessages);
        long startTime = System.currentTimeMillis();
        invokeBeforeCompact(
                -1,
                CompactTrigger.TOOL_RESULT,
                currentMessages.size(),
                currentTotalTokens,
                chatContext);
        try {
            logger.warning(
                    "tool result exceeds compact threshold, tool: "
                            + toolRequest.name()
                            + ", tokens: "
                            + currentTotalTokens
                            + "/"
                            + config.getMaxContextTokens());

            String truncated = truncateToolResult(toolRequest, toolResult, currentTotalTokens);
            logger.info(
                    "tool result truncated, tool: "
                            + toolRequest.name()
                            + ", tokens: "
                            + TokenStatsUtil.estimateTextTokens(toolResult)
                            + " -> "
                            + TokenStatsUtil.estimateTextTokens(truncated));
            int afterTokens =
                    currentTotalTokens
                            - TokenStatsUtil.estimateTextTokens(toolResult)
                            + TokenStatsUtil.estimateTextTokens(truncated);
            completeCompact(
                    CompactEvent.success(
                            chatContext.getMemoryId(),
                            -1,
                            CompactTrigger.TOOL_RESULT,
                            System.currentTimeMillis() - startTime,
                            currentMessages.size(),
                            currentMessages.size(),
                            currentTotalTokens,
                            afterTokens,
                            config.getMaxContextTokens()),
                    chatContext);
            return truncated;
        } catch (Exception exception) {
            completeCompact(
                    CompactEvent.failure(
                            chatContext.getMemoryId(),
                            -1,
                            CompactTrigger.TOOL_RESULT,
                            System.currentTimeMillis() - startTime,
                            currentMessages.size(),
                            currentTotalTokens,
                            config.getMaxContextTokens(),
                            errorMessage(exception)),
                    chatContext);
            logger.log(
                    Level.WARNING,
                    "tool result truncation failed, keep original result, tool: "
                            + toolRequest.name(),
                    exception);
            return toolResult;
        }
    }

    @Override
    public List<String> afterConcurrentToolExecution(
            List<ToolExecutionRequest> toolRequests,
            List<String> toolResults,
            AgentChatContext chatContext) {
        if (toolRequests == null || toolResults == null || chatContext == null) {
            return toolResults;
        }

        ChatMemory chatMemory = chatContext.getChatMemory();
        if (chatMemory == null) {
            return toolResults;
        }
        List<ChatMessage> currentMessages = new ArrayList<ChatMessage>(chatMemory.messages());
        int size = Math.min(toolRequests.size(), toolResults.size());
        for (int i = 0; i < size; i++) {
            currentMessages.add(
                    new ToolExecutionResultMessage(
                            toolRequests.get(i).id(),
                            toolRequests.get(i).name(),
                            toolResults.get(i) == null ? "" : toolResults.get(i)));
        }

        if (!TokenStatsUtil.needCompress(
                currentMessages, config.getMaxContextTokens(), config.getCompressThreshold())) {
            return toolResults;
        }

        int currentTotalTokens = TokenStatsUtil.estimateTotalTokens(currentMessages);
        long startTime = System.currentTimeMillis();
        invokeBeforeCompact(
                -1,
                CompactTrigger.CONCURRENT_TOOL_RESULT,
                currentMessages.size(),
                currentTotalTokens,
                chatContext);
        try {
            logger.warning(
                    "concurrent tool results exceed compact threshold, tools: "
                            + toolRequests.size()
                            + ", tokens: "
                            + currentTotalTokens
                            + "/"
                            + config.getMaxContextTokens());

            List<String> processed = new ArrayList<String>(toolRequests.size());
            for (int i = 0; i < toolRequests.size(); i++) {
                String result = i < toolResults.size() ? toolResults.get(i) : "";
                processed.add(
                        truncateToolResult(
                                toolRequests.get(i),
                                result == null ? "" : result,
                                currentTotalTokens));
            }
            int afterTokens = TokenStatsUtil.estimateTotalTokens(chatMemory.messages());
            for (int i = 0; i < processed.size(); i++) {
                ToolExecutionRequest request = toolRequests.get(i);
                afterTokens +=
                        TokenStatsUtil.estimateMessageTokens(
                                new ToolExecutionResultMessage(
                                        request.id(), request.name(), processed.get(i)));
            }
            completeCompact(
                    CompactEvent.success(
                            chatContext.getMemoryId(),
                            -1,
                            CompactTrigger.CONCURRENT_TOOL_RESULT,
                            System.currentTimeMillis() - startTime,
                            currentMessages.size(),
                            currentMessages.size(),
                            currentTotalTokens,
                            afterTokens,
                            config.getMaxContextTokens()),
                    chatContext);
            return processed;
        } catch (Exception exception) {
            completeCompact(
                    CompactEvent.failure(
                            chatContext.getMemoryId(),
                            -1,
                            CompactTrigger.CONCURRENT_TOOL_RESULT,
                            System.currentTimeMillis() - startTime,
                            currentMessages.size(),
                            currentTotalTokens,
                            config.getMaxContextTokens(),
                            errorMessage(exception)),
                    chatContext);
            logger.log(
                    Level.WARNING,
                    "concurrent tool result truncation failed, keep original results",
                    exception);
            return toolResults;
        }
    }

    /**
     * 一档压缩（仅摘要）：保留 system + 最近 %keepRatio% 窗口原文，早期历史生成一条摘要。
     *
     * <p>适用于「已过压缩阈值、但尚未超出上下文上限」的常规情况——请求还能正常发出去， 有预算做保真压缩，不做任何硬裁剪。
     */
    private List<ChatMessage> performCompression(
            List<ChatMessage> messages, AgentChatContext chatContext) {
        return performCompression(messages, chatContext, config.getMaxContextTokens());
    }

    /**
     * 压缩主流程（**唯一的压缩实现**，一档 / 二档共用，只是预算基数不同）。
     *
     * <p>做法：保留 system + 最近 {@code budget × keepRatio%} 窗口原文， 早期历史交给 LLM 生成一条摘要替换。
     *
     * @param budgetTokens 本次压缩的预算基数：一档用 maxContextTokens； 二档（已超上限）用小得多的水位（见 {@link
     *     #HARD_TRIM_TARGET_PERCENT}）， 让「保留窗口 + 摘要」都按更紧的口径收缩，从而一次就把水位压下来。
     */
    private List<ChatMessage> performCompression(
            List<ChatMessage> messages, AgentChatContext chatContext, int budgetTokens) {
        List<ChatMessage> systemMessages = new ArrayList<ChatMessage>();
        List<ChatMessage> otherMessages = new ArrayList<ChatMessage>();
        for (ChatMessage message : messages) {
            if (message.type() == ChatMessageType.SYSTEM) {
                systemMessages.add(message);
            } else {
                otherMessages.add(message);
            }
        }

        int keepTokens = (int) ((long) budgetTokens * config.getKeepRatio() / 100L);
        KeepResult keepResult = selectRecentGroupsFromEnd(otherMessages, keepTokens);

        List<ChatMessage> result = new ArrayList<ChatMessage>();
        result.addAll(systemMessages);
        if (!keepResult.getCompressMessages().isEmpty()) {
            result.add(
                    generateSummary(keepResult.getCompressMessages(), chatContext, budgetTokens));
        }
        result.addAll(keepResult.getKeepMessages());
        return result.isEmpty() ? messages : result;
    }

    /**
     * 二档压缩（预算收紧的同一套压缩流程）：上下文已超出上限时的兜底处理。
     *
     * <p><b>与一档完全复用同一套实现</b>（{@link #performCompression}、 {@link
     * #truncateByCategory}），唯一区别是<strong>预算基数收紧</strong>：
     *
     * <table border="1">
     *   <caption>两档对照表（与设计文档 7.2 节一致）</caption>
     *   <tr>
     *     <th>维度</th><th>一档（过阈值）</th><th>二档（超上限 / 失败兜底）</th>
     *   </tr>
     *   <tr>
     *     <td>触发条件</td>
     *     <td>compressThreshold% &le; usage &lt; 100%</td>
     *     <td>usage &ge; maxContextTokens 或 forced 标记</td>
     *   </tr>
     *   <tr>
     *     <td>调用</td>
     *     <td>{@code performCompression(messages, ctx)}</td>
     *     <td>{@code compressWithTightBudget(messages, ctx, toolsTokens)}</td>
     *   </tr>
     *   <tr>
     *     <td>预算基数</td>
     *     <td>maxContextTokens</td>
     *     <td>maxContextTokens × {@value #HARD_TRIM_TARGET_PERCENT}% − toolsTokens</td>
     *   </tr>
     *   <tr>
     *     <td>保留窗口</td>
     *     <td>keepRatio%(40%) × 预算</td>
     *     <td>同公式，但预算只有 60% → 窗口更小</td>
     *   </tr>
     *   <tr>
     *     <td>摘要输入裁剪</td>
     *     <td>truncateByCategory（30%/50% × 预算）</td>
     *     <td>同一方法，预算收紧后上限同步变小</td>
     *   </tr>
     *   <tr>
     *     <td>摘要输出上限</td>
     *     <td>30% × 预算</td>
     *     <td>同一公式，随预算收紧</td>
     *   </tr>
     *   <tr>
     *     <td>行为</td>
     *     <td>保留 system + 最近窗口，其余摘要</td>
     *     <td>同上流程，但窗口与摘要都按更紧预算收缩</td>
     *   </tr>
     * </table>
     *
     * <p>为什么二档要收紧预算而不是简单照一档做：一档压缩后水位通常会落在 {@code 摘要 + keepRatio% 窗口} 附近，若当前已超上限（如 120%），按一档预算压完可能仍在
     * 100% 以上 → 下一轮立刻再次超限 → 反复压缩。收紧预算（60% 水位）可一次压到安全区。
     *
     * @param messages 原始消息列表
     * @param chatContext 会话上下文
     * @param toolsTokens 本次请求 tools schema 的估算 token（预算要扣掉它）
     */
    private List<ChatMessage> compressWithTightBudget(
            List<ChatMessage> messages, AgentChatContext chatContext, int toolsTokens) {
        int max = config.getMaxContextTokens();
        if (max <= 0) {
            return performCompression(messages, chatContext);
        }
        int target = (int) ((long) max * HARD_TRIM_TARGET_PERCENT / 100L);
        // 预算扣掉 tools schema：给 tools 留出位置，否则压完仍可能超限。
        int budget = Math.max(target - toolsTokens, MIN_TOOL_RESULT_TOKENS);
        logger.info(
                "compact tier 2, tighten budget to "
                        + budget
                        + " (target "
                        + HARD_TRIM_TARGET_PERCENT
                        + "% of "
                        + max
                        + " minus tools "
                        + toolsTokens
                        + ")");
        return performCompression(messages, chatContext, budget);
    }

    private KeepResult selectRecentGroupsFromEnd(List<ChatMessage> messages, int maxTokens) {
        if (messages == null || messages.isEmpty()) {
            return KeepResult.keepAll(messages);
        }

        List<List<ChatMessage>> groups = groupMessages(messages);
        int totalTokens = 0;
        int keepStartGroupIndex = groups.size();

        for (int i = groups.size() - 1; i >= 0; i--) {
            int groupTokens = 0;
            for (ChatMessage message : groups.get(i)) {
                groupTokens += TokenStatsUtil.estimateMessageTokens(message);
            }

            if (keepStartGroupIndex == groups.size()) {
                keepStartGroupIndex = i;
                totalTokens += groupTokens;
                continue;
            }

            if (totalTokens + groupTokens <= maxTokens) {
                totalTokens += groupTokens;
                keepStartGroupIndex = i;
            } else {
                break;
            }
        }

        if (keepStartGroupIndex == 0) {
            return KeepResult.keepAll(messages);
        }
        return KeepResult.partial(
                flattenGroups(groups.subList(keepStartGroupIndex, groups.size())),
                flattenGroups(groups.subList(0, keepStartGroupIndex)));
    }

    private ChatMessage generateSummary(List<ChatMessage> messages, AgentChatContext chatContext) {
        return generateSummary(messages, chatContext, config.getMaxContextTokens());
    }

    /**
     * 生成摘要：输入按类别裁剪（{@link #truncateByCategory}）后交给 LLM 摘要， 摘要输出再按预算截断。预算基数与 {@link
     * #performCompression} 保持同一口径。
     */
    private ChatMessage generateSummary(
            List<ChatMessage> messages, AgentChatContext chatContext, int budgetTokens) {
        List<ChatMessage> truncated = truncateByCategory(messages, budgetTokens);
        int maxSummaryTokens = (int) ((long) budgetTokens * config.getMaxSystemRatio() / 100L);
        String conversation = TokenStatsUtil.formatConversation(truncated, maxSummaryTokens);
        String prompt = buildSummaryPrompt(conversation);

        ChatModel chatModel = chatContext.getChatModel();
        if (chatModel == null) {
            throw new IllegalStateException("ChatModel is null, cannot generate summary");
        }

        String summary = chatModel.chat(prompt);
        if (summary == null) {
            summary = "";
        }
        if (TokenStatsUtil.estimateTextTokens(summary) > maxSummaryTokens) {
            summary = TokenStatsUtil.truncateText(summary, maxSummaryTokens);
        }

        return SystemMessage.from(
                SUMMARY_MARKER
                        + "\n"
                        + summary
                        + "\n\n---\nContinue the task based on the summary above.");
    }

    /**
     * 按类别裁剪（**唯一的裁剪策略实现**）：system 消息 ≤ 预算 × maxSystemRatio%， 其余消息 ≤ 预算 × maxOtherRatio%；USER
     * 消息一律不裁（用户诉求必须完整保留）。
     *
     * <p>复用点：一档（预算 = maxContextTokens）与二档（预算 = 收紧后的水位）共用本方法， 摘要输入裁剪（{@link
     * #generateSummary}）也走它，没有第二套裁剪逻辑。
     *
     * @param messages 待裁剪消息
     * @param budgetTokens 本次裁剪的预算基数
     */
    private List<ChatMessage> truncateByCategory(List<ChatMessage> messages, int budgetTokens) {
        int maxSystemTokens = (int) ((long) budgetTokens * config.getMaxSystemRatio() / 100L);
        int maxOtherTokens = (int) ((long) budgetTokens * config.getMaxOtherRatio() / 100L);
        List<ChatMessage> result = new ArrayList<ChatMessage>();
        int systemTokens = 0;
        int otherTokens = 0;
        for (ChatMessage message : messages) {
            int messageTokens = TokenStatsUtil.estimateMessageTokens(message);
            if (message.type() == ChatMessageType.SYSTEM) {
                if (systemTokens + messageTokens <= maxSystemTokens) {
                    result.add(message);
                    systemTokens += messageTokens;
                } else if (systemTokens < maxSystemTokens) {
                    int remaining = maxSystemTokens - systemTokens;
                    result.add(
                            SystemMessage.from(
                                    TokenStatsUtil.truncateText(
                                            TokenStatsUtil.getMessageContent(message), remaining)));
                    systemTokens = maxSystemTokens;
                }
            } else if (message.type() == ChatMessageType.USER) {
                result.add(message);
            } else if (otherTokens + messageTokens <= maxOtherTokens) {
                result.add(message);
                otherTokens += messageTokens;
            } else if (otherTokens < maxOtherTokens) {
                int remaining = maxOtherTokens - otherTokens;
                result.add(
                        TokenStatsUtil.createTruncatedMessage(
                                message,
                                TokenStatsUtil.truncateText(
                                        TokenStatsUtil.getMessageContent(message), remaining)));
                otherTokens = maxOtherTokens;
            }
        }
        return result;
    }

    private void replaceMemory(ChatMemory chatMemory, List<ChatMessage> messages) {
        if (chatMemory == null) {
            return;
        }
        List<ChatMessage> original = new ArrayList<ChatMessage>(chatMemory.messages());
        try {
            chatMemory.clear();
            for (ChatMessage message : messages) {
                chatMemory.add(message);
            }
        } catch (RuntimeException exception) {
            try {
                chatMemory.clear();
                for (ChatMessage message : original) {
                    chatMemory.add(message);
                }
            } catch (RuntimeException rollbackException) {
                logger.log(Level.WARNING, "chat memory rollback failed", rollbackException);
            }
            throw exception;
        }
    }

    private String truncateToolResult(
            ToolExecutionRequest toolRequest, String toolResult, int currentTotalTokens) {
        int targetTotalTokens =
                (int) ((long) config.getMaxContextTokens() * config.getCompressThreshold() / 100L);
        int needReduce = currentTotalTokens - targetTotalTokens;
        if (needReduce <= 0) {
            return toolResult;
        }

        int resultTokens = TokenStatsUtil.estimateTextTokens(toolResult);
        int targetResultTokens = Math.max(resultTokens - needReduce, MIN_TOOL_RESULT_TOKENS);
        String truncated = TokenStatsUtil.truncateText(toolResult, targetResultTokens);

        double currentPercent = (double) currentTotalTokens / config.getMaxContextTokens() * 100;
        return String.format(
                "【工具执行结果已截断】\n"
                        + "上下文使用率: %.1f%% (压缩阈值: %d%%)，为避免超出上下文限制，工具 \"%s\" 的结果已被截断。\n"
                        + "原始估算: %d tokens，截断后: %d tokens。\n"
                        + "建议：缩小查询范围、增加筛选条件或分页获取。\n\n"
                        + "截断后的内容：\n%s",
                currentPercent,
                config.getCompressThreshold(),
                toolRequest.name(),
                resultTokens,
                targetResultTokens,
                truncated);
    }

    private String buildSummaryPrompt(String conversation) {
        return SUMMARY_PROMPT
                + "\n\nConversation history to compress:\n"
                + conversation
                + "\nReturn only the structured summary. Do not wrap it in code fences.";
    }

    private static String errorMessage(Exception exception) {
        return exception.getMessage() == null
                ? exception.getClass().getSimpleName()
                : exception.getMessage();
    }

    private static List<List<ChatMessage>> groupMessages(List<ChatMessage> messages) {
        List<List<ChatMessage>> groups = new ArrayList<List<ChatMessage>>();
        for (int index = 0; index < messages.size(); index++) {
            ChatMessage message = messages.get(index);
            List<ChatMessage> group = new ArrayList<ChatMessage>();
            group.add(message);

            if (message.type() == ChatMessageType.AI
                    && ((AiMessage) message).hasToolExecutionRequests()) {
                while (index + 1 < messages.size()
                        && messages.get(index + 1).type()
                                == ChatMessageType.TOOL_EXECUTION_RESULT) {
                    group.add(messages.get(++index));
                }
            }
            groups.add(group);
        }
        return groups;
    }

    private static List<ChatMessage> flattenGroups(List<List<ChatMessage>> groups) {
        List<ChatMessage> messages = new ArrayList<ChatMessage>();
        for (List<ChatMessage> group : groups) {
            messages.addAll(group);
        }
        return messages;
    }

    private static final class KeepResult {

        private final List<ChatMessage> keepMessages;
        private final List<ChatMessage> compressMessages;

        private KeepResult(List<ChatMessage> keepMessages, List<ChatMessage> compressMessages) {
            this.keepMessages = keepMessages;
            this.compressMessages = compressMessages;
        }

        private static KeepResult keepAll(List<ChatMessage> messages) {
            return new KeepResult(
                    messages == null
                            ? new ArrayList<ChatMessage>()
                            : new ArrayList<ChatMessage>(messages),
                    new ArrayList<ChatMessage>());
        }

        private static KeepResult partial(
                List<ChatMessage> keepMessages, List<ChatMessage> compressMessages) {
            return new KeepResult(keepMessages, compressMessages);
        }

        private List<ChatMessage> getKeepMessages() {
            return keepMessages;
        }

        private List<ChatMessage> getCompressMessages() {
            return compressMessages;
        }
    }

    /**
     * 校准状态：{@code 真实 inputTokens ÷ 估算值} 的滑动收敛比值。
     *
     * <p>不可变对象（整体替换而非原地修改），保证并发读到的始终是自洽快照； 构造时即 clamp 到 [{@value #CALIBRATION_RATIO_MIN}, {@value
     * #CALIBRATION_RATIO_MAX}]。
     */
    static final class Calibration {
        final double ratio;

        Calibration(double ratio) {
            this.ratio = Math.min(CALIBRATION_RATIO_MAX, Math.max(CALIBRATION_RATIO_MIN, ratio));
        }
    }

    public static class CompactConfig {

        private final int maxContextTokens;
        private final int compressThreshold;
        private final int keepRatio;
        private final int maxSystemRatio;
        private final int maxOtherRatio;

        private CompactConfig(Builder builder) {
            this.maxContextTokens = builder.maxContextTokens;
            this.compressThreshold = builder.compressThreshold;
            this.keepRatio = builder.keepRatio;
            this.maxSystemRatio = builder.maxSystemRatio;
            this.maxOtherRatio = builder.maxOtherRatio;
        }

        public static CompactConfig defaultConfig() {
            return builder().build();
        }

        public static Builder builder() {
            return new Builder();
        }

        public int getMaxContextTokens() {
            return maxContextTokens;
        }

        public int getCompressThreshold() {
            return compressThreshold;
        }

        public int getKeepRatio() {
            return keepRatio;
        }

        public int getMaxSystemRatio() {
            return maxSystemRatio;
        }

        public int getMaxOtherRatio() {
            return maxOtherRatio;
        }

        public static class Builder {

            private int maxContextTokens = 1000000;
            private int compressThreshold = 80;
            private int keepRatio = 40;
            private int maxSystemRatio = 30;
            private int maxOtherRatio = 50;

            private Builder() {}

            public Builder maxContextTokens(int maxContextTokens) {
                this.maxContextTokens = maxContextTokens;
                return this;
            }

            public Builder compressThreshold(int compressThreshold) {
                this.compressThreshold = clamp(compressThreshold, 0, 100);
                return this;
            }

            public Builder keepRatio(int keepRatio) {
                this.keepRatio = clamp(keepRatio, 10, 100);
                return this;
            }

            public Builder maxSystemRatio(int maxSystemRatio) {
                this.maxSystemRatio = clamp(maxSystemRatio, 0, 100);
                return this;
            }

            public Builder maxOtherRatio(int maxOtherRatio) {
                this.maxOtherRatio = clamp(maxOtherRatio, 0, 100);
                return this;
            }

            public CompactConfig build() {
                if (maxContextTokens <= 0) {
                    throw new IllegalArgumentException("maxContextTokens must be greater than 0");
                }
                if (maxSystemRatio + maxOtherRatio > 100) {
                    throw new IllegalArgumentException(
                            "maxSystemRatio + maxOtherRatio must not exceed 100");
                }
                return new CompactConfig(this);
            }

            private static int clamp(int value, int min, int max) {
                return Math.min(max, Math.max(min, value));
            }
        }
    }
}
