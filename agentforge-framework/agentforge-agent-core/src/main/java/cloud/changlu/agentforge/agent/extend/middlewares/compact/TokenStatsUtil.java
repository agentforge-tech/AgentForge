package cloud.changlu.agentforge.agent.extend.middlewares.compact;

import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.message.ChatMessage;
import cloud.changlu.agentforge.model.chat.message.ChatMessageType;
import cloud.changlu.agentforge.model.chat.message.Content;
import cloud.changlu.agentforge.model.chat.message.ImageContent;
import cloud.changlu.agentforge.model.chat.message.SystemMessage;
import cloud.changlu.agentforge.model.chat.message.TextContent;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionResultMessage;
import cloud.changlu.agentforge.model.chat.message.UserMessage;
import cloud.changlu.agentforge.model.tool.spec.ToolParameters;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;

import java.util.List;
import java.util.Map;

public final class TokenStatsUtil {

    private static final int ASCII_UNITS = 1;
    private static final int WIDE_UNITS = 4;
    private static final int UNITS_PER_TOKEN = 4;

    private static final int SYSTEM_OVERHEAD = 10;
    private static final int USER_OVERHEAD = 5;
    private static final int AI_OVERHEAD = 15;
    private static final int TOOL_OVERHEAD = 20;
    private static final int TOOL_CALL_EXTRA = 20;

    /** 单张图片的固定 token 估算，与主流厂商计费口径同量级。 */
    private static final int IMAGE_TOKEN_ESTIMATE = 1000;

    private static final String[] SENTENCE_BOUNDARIES = {"。", "！", "？", "\n", ".", "!", "?"};

    private TokenStatsUtil() {}

    public static int estimateTextTokens(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int units = 0;
        for (int i = 0; i < text.length(); i++) {
            units += isWideChar(text.charAt(i)) ? WIDE_UNITS : ASCII_UNITS;
        }
        return Math.max(units / UNITS_PER_TOKEN, 1);
    }

    public static int estimateMessageTokens(ChatMessage message) {
        if (message == null) {
            return 0;
        }
        int tokens = estimateTextTokens(getMessageContent(message));
        if (message.type() == ChatMessageType.USER) {
            tokens += imageContentTokens((UserMessage) message);
        }
        if (message.type() == ChatMessageType.SYSTEM) {
            tokens += SYSTEM_OVERHEAD;
        } else if (message.type() == ChatMessageType.USER) {
            tokens += USER_OVERHEAD;
        } else if (message.type() == ChatMessageType.AI) {
            tokens += AI_OVERHEAD;
            AiMessage aiMessage = (AiMessage) message;
            tokens += aiMessage.toolExecutionRequests().size() * TOOL_CALL_EXTRA;
            // tool call 的实际参数（arguments JSON）也是发给模型的输入 token：
            // 一次大参数工具调用（如写文件的脚本）可达数 K token，
            // 原实现只按「个数 × 20」固定加成、不计参数内容，会系统性低估。
            tokens += toolCallArgumentsTokens(aiMessage);
        } else if (message.type() == ChatMessageType.TOOL_EXECUTION_RESULT) {
            tokens += TOOL_OVERHEAD;
        }
        return Math.max(tokens, 1);
    }

    /**
     * 估算一条 AI 消息内全部 tool call 的参数文本 token（arguments JSON 原样折算）。
     *
     * <p>这些参数会随请求发给模型（作为助手消息的 tool_calls 字段）， 属于真实输入 token；只按调用个数加固定开销会漏掉大参数工具调用（如内联脚本）。
     */
    private static int toolCallArgumentsTokens(AiMessage aiMessage) {
        if (aiMessage.toolExecutionRequests() == null
                || aiMessage.toolExecutionRequests().isEmpty()) {
            return 0;
        }
        int total = 0;
        for (ToolExecutionRequest request : aiMessage.toolExecutionRequests()) {
            if (request == null) {
                continue;
            }
            total += estimateTextTokens(request.name());
            total += estimateTextTokens(request.arguments());
        }
        return total;
    }

    public static int estimateTotalTokens(List<ChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (ChatMessage message : messages) {
            total += estimateMessageTokens(message);
        }
        return total;
    }

    /**
     * 连同工具 schema 一起估算请求 token（推荐的完整口径）。
     *
     * <p><b>为什么必须计入 tools</b>：发给模型的 prompt 除了 messages 还包含 tools 定义 （每个工具的 name + description +
     * parameters JSON Schema），这是实打实的输入 token。 实测 21 个工具约 11.5K token，占 32K 上下文的约三分之一——只算 messages
     * 会系统性低估， 导致压缩阈值（80%）永远到不了，会话最终撞上游上下文上限而持续失败。
     *
     * <p><b>与校准的关系</b>：此方法解决「结构缺块」（口径少算 tools）， {@code CompactSummarizationMiddleware}
     * 的校准比值解决「密度差异」（分词器差异）。 判定与采样必须使用同一口径，否则比值会虚高。
     *
     * @param messages 消息列表
     * @param tools 工具声明列表，可为 null / 空
     * @return messages 估算 + tools schema 估算
     */
    public static int estimateTotalTokens(
            List<ChatMessage> messages, List<ToolSpecification> tools) {
        return estimateTotalTokens(messages) + estimateToolsTokens(tools);
    }

    /**
     * 估算工具 schema 的 token 开销。
     *
     * <p>做法：把每个工具的 name、description、parameters schema（{@code toMap()} 的 {@code
     * toString()}）拼接成一段文本，按 {@link #estimateTextTokens} 的字符折算规则折算。 与网关侧「(messages + tools) 字符数 ÷
     * 4」口径一致，便于两端数字对齐。
     *
     * <p>无副作用、不依赖 JSON 库（不引入 dependency-free 之外的依赖）。
     *
     * @param tools 工具声明列表，null / 空返回 0
     */
    public static int estimateToolsTokens(List<ToolSpecification> tools) {
        if (tools == null || tools.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (ToolSpecification tool : tools) {
            if (tool == null) {
                continue;
            }
            StringBuilder builder = new StringBuilder();
            builder.append(tool.name() == null ? "" : tool.name());
            builder.append(' ');
            builder.append(tool.description() == null ? "" : tool.description());
            ToolParameters parameters = tool.parameters();
            if (parameters != null) {
                Map<String, Object> schema = parameters.toMap();
                if (schema != null && !schema.isEmpty()) {
                    builder.append(' ').append(schema.toString());
                }
            }
            total += estimateTextTokens(builder.toString());
        }
        return total;
    }

    public static String getMessageContent(ChatMessage message) {
        if (message == null) {
            return "";
        }
        if (message.type() == ChatMessageType.SYSTEM) {
            return ((SystemMessage) message).text();
        }
        if (message.type() == ChatMessageType.USER) {
            UserMessage userMessage = (UserMessage) message;
            if (userMessage.hasSingleText()) {
                return userMessage.singleText();
            }
            StringBuilder builder = new StringBuilder();
            for (Content content : userMessage.contents()) {
                if (content instanceof TextContent) {
                    builder.append(((TextContent) content).text()).append(' ');
                } else if (content instanceof ImageContent) {
                    // 图片不计入字符统计，由 estimateMessageTokens 单独加成
                    builder.append("[image] ");
                }
            }
            return builder.toString();
        }
        if (message.type() == ChatMessageType.AI) {
            AiMessage aiMessage = (AiMessage) message;
            if (aiMessage.text() != null && !aiMessage.text().isEmpty()) {
                return aiMessage.text();
            }
            int toolCalls = aiMessage.toolExecutionRequests().size();
            return toolCalls == 0 ? "" : "[tool calls: " + toolCalls + "]";
        }
        if (message.type() == ChatMessageType.TOOL_EXECUTION_RESULT) {
            return ((ToolExecutionResultMessage) message).text();
        }
        return message.toString();
    }

    public static String getRoleName(ChatMessage message) {
        if (message == null) {
            return "unknown";
        }
        if (message.type() == ChatMessageType.SYSTEM) {
            return "system";
        }
        if (message.type() == ChatMessageType.USER) {
            return "user";
        }
        if (message.type() == ChatMessageType.AI) {
            return "assistant";
        }
        if (message.type() == ChatMessageType.TOOL_EXECUTION_RESULT) {
            return "tool";
        }
        return "custom";
    }

    public static String truncateText(String text, int maxTokens) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        if (maxTokens <= 0) {
            return "";
        }
        if (estimateTextTokens(text) <= maxTokens) {
            return text;
        }

        int budgetUnits = maxTokens * UNITS_PER_TOKEN;
        int usedUnits = 0;
        int cutIndex = 0;
        for (int i = 0; i < text.length(); i++) {
            int cost = isWideChar(text.charAt(i)) ? WIDE_UNITS : ASCII_UNITS;
            if (usedUnits + cost > budgetUnits) {
                break;
            }
            usedUnits += cost;
            cutIndex = i + 1;
        }

        if (cutIndex <= 0) {
            cutIndex = Math.min(1, text.length());
        }
        int boundary = findSentenceBoundary(text, cutIndex);
        if (boundary > cutIndex * 7 / 10) {
            cutIndex = boundary;
        }
        return text.substring(0, cutIndex) + "...[truncated]";
    }

    public static ChatMessage createTruncatedMessage(
            ChatMessage original, String truncatedContent) {
        if (original == null) {
            return null;
        }
        if (original.type() == ChatMessageType.SYSTEM) {
            return SystemMessage.from(truncatedContent);
        }
        if (original.type() == ChatMessageType.USER) {
            return UserMessage.from(truncatedContent);
        }
        if (original.type() == ChatMessageType.AI) {
            return AiMessage.from(truncatedContent);
        }
        if (original.type() == ChatMessageType.TOOL_EXECUTION_RESULT) {
            ToolExecutionResultMessage toolMessage = (ToolExecutionResultMessage) original;
            return new ToolExecutionResultMessage(
                    toolMessage.id(), toolMessage.toolName(), truncatedContent);
        }
        return original;
    }

    public static String formatConversation(List<ChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (ChatMessage message : messages) {
            builder.append(getRoleName(message))
                    .append(": ")
                    .append(getMessageContent(message))
                    .append('\n');
        }
        return builder.toString();
    }

    public static String formatConversation(List<ChatMessage> messages, int maxTokens) {
        if (messages == null || messages.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        int currentTokens = 0;
        for (ChatMessage message : messages) {
            String role = getRoleName(message);
            String content = getMessageContent(message);
            String line = role + ": " + content + "\n";
            int lineTokens = estimateTextTokens(line);

            if (currentTokens + lineTokens > maxTokens) {
                int remaining = maxTokens - currentTokens;
                if (remaining > 1) {
                    int contentBudget = Math.max(remaining - estimateTextTokens(role + ": \n"), 1);
                    builder.append(role)
                            .append(": ")
                            .append(truncateText(content, contentBudget))
                            .append('\n');
                }
                break;
            }

            builder.append(line);
            currentTokens += lineTokens;
        }
        return builder.toString();
    }

    public static TokenStats calculate(List<ChatMessage> messages, int maxContextTokens) {
        if (messages == null || messages.isEmpty()) {
            return new TokenStats(0, 0, 0, 0, 0, maxContextTokens);
        }

        int totalTokens = 0;
        int systemTokens = 0;
        int userTokens = 0;
        int aiTokens = 0;
        int toolTokens = 0;

        for (ChatMessage message : messages) {
            int tokens = estimateMessageTokens(message);
            totalTokens += tokens;
            if (message.type() == ChatMessageType.SYSTEM) {
                systemTokens += tokens;
            } else if (message.type() == ChatMessageType.USER) {
                userTokens += tokens;
            } else if (message.type() == ChatMessageType.AI) {
                aiTokens += tokens;
            } else if (message.type() == ChatMessageType.TOOL_EXECUTION_RESULT) {
                toolTokens += tokens;
            }
        }

        return new TokenStats(
                totalTokens, systemTokens, userTokens, aiTokens, toolTokens, maxContextTokens);
    }

    public static double getTotalPercentage(List<ChatMessage> messages, int maxContextTokens) {
        return calculate(messages, maxContextTokens).getTotalPercent();
    }

    public static boolean needCompress(
            List<ChatMessage> messages, int maxContextTokens, int thresholdPercent) {
        if (maxContextTokens <= 0) {
            return false;
        }
        double percentage = (double) estimateTotalTokens(messages) / maxContextTokens * 100;
        return percentage >= thresholdPercent;
    }

    /**
     * 按给定 token 数（通常是校准后的判定值 = 原始估算 × 校准比值）判定是否达到压缩阈值。
     *
     * <p>包内方法：供 {@code CompactSummarizationMiddleware} 内部使用， 外部调用方仍走 {@link #needCompress(List,
     * int, int)} 原签名（兼容不受影响）。
     */
    static boolean needCompress(int tokens, int maxContextTokens, int thresholdPercent) {
        if (maxContextTokens <= 0 || tokens <= 0) {
            return false;
        }
        return (double) tokens / maxContextTokens * 100 >= thresholdPercent;
    }

    private static int imageContentTokens(UserMessage message) {
        int count = 0;
        for (Content content : message.contents()) {
            if (content instanceof ImageContent) {
                count++;
            }
        }
        return count * IMAGE_TOKEN_ESTIMATE;
    }

    private static boolean isWideChar(char value) {
        return value >= 0x2E80;
    }

    private static int findSentenceBoundary(String text, int fromIndex) {
        int best = -1;
        for (String boundary : SENTENCE_BOUNDARIES) {
            int index = text.lastIndexOf(boundary, Math.max(fromIndex - 1, 0));
            if (index >= 0 && index + 1 > best) {
                best = index + 1;
            }
        }
        return best;
    }

    public static final class TokenStats {

        private final int totalTokens;
        private final int systemTokens;
        private final int userTokens;
        private final int aiTokens;
        private final int toolTokens;
        private final int maxContextTokens;

        private final double totalPercentage;
        private final double systemPercentage;
        private final double userPercentage;
        private final double aiPercentage;
        private final double toolPercentage;

        public TokenStats(
                int totalTokens,
                int systemTokens,
                int userTokens,
                int aiTokens,
                int toolTokens,
                int maxContextTokens) {
            this.totalTokens = totalTokens;
            this.systemTokens = systemTokens;
            this.userTokens = userTokens;
            this.aiTokens = aiTokens;
            this.toolTokens = toolTokens;
            this.maxContextTokens = maxContextTokens;

            int safeMax = maxContextTokens <= 0 ? 1 : maxContextTokens;
            this.totalPercentage = (double) totalTokens / safeMax * 100;
            this.systemPercentage = (double) systemTokens / safeMax * 100;
            this.userPercentage = (double) userTokens / safeMax * 100;
            this.aiPercentage = (double) aiTokens / safeMax * 100;
            this.toolPercentage = (double) toolTokens / safeMax * 100;
        }

        public int getTotalTokens() {
            return totalTokens;
        }

        public int getSystemTokens() {
            return systemTokens;
        }

        public int getUserTokens() {
            return userTokens;
        }

        public int getAiTokens() {
            return aiTokens;
        }

        public int getToolTokens() {
            return toolTokens;
        }

        public int getMaxContextTokens() {
            return maxContextTokens;
        }

        public double getTotalPercent() {
            return totalPercentage;
        }

        public double getSystemPercent() {
            return systemPercentage;
        }

        public double getUserPercent() {
            return userPercentage;
        }

        public double getAiPercent() {
            return aiPercentage;
        }

        public double getToolPercent() {
            return toolPercentage;
        }

        public boolean isOverThreshold(int thresholdPercent) {
            return totalPercentage >= thresholdPercent;
        }

        public String getDistribution() {
            return String.format(
                    "total:%d(%.1f%%) system:%d(%.1f%%) user:%d(%.1f%%) ai:%d(%.1f%%) tool:%d(%.1f%%)",
                    totalTokens,
                    totalPercentage,
                    systemTokens,
                    systemPercentage,
                    userTokens,
                    userPercentage,
                    aiTokens,
                    aiPercentage,
                    toolTokens,
                    toolPercentage);
        }

        @Override
        public String toString() {
            return "TokenStats{"
                    + "total="
                    + totalTokens
                    + "("
                    + String.format("%.1f", totalPercentage)
                    + "%), max="
                    + maxContextTokens
                    + ", "
                    + getDistribution()
                    + '}';
        }
    }
}
