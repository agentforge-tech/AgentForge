package cloud.changlu.agentforge.model.xinference.chat;

import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.message.ChatMessage;
import cloud.changlu.agentforge.model.chat.message.ChatMessageType;
import cloud.changlu.agentforge.model.chat.message.Content;
import cloud.changlu.agentforge.model.chat.message.ImageContent;
import cloud.changlu.agentforge.model.chat.message.TextContent;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionResultMessage;
import cloud.changlu.agentforge.model.chat.message.UserMessage;
import cloud.changlu.agentforge.model.chat.request.ChatRequestParameters;
import cloud.changlu.agentforge.model.chat.request.ToolChoice;
import cloud.changlu.agentforge.model.internal.json.Json;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Xinference（OpenAI-compatible Chat Completions）线协议工具类，供 {@link XinferenceChatModel} 与 {@link
 * XinferenceStreamingChatModel} 共用。
 *
 * <p>包级私有：这是 Xinference 适配器的实现细节，不属于 AgentForge 公共 API。
 *
 * <p>职责：
 *
 * <ul>
 *   <li>{@link ChatMessage} → {@code messages[]}（assistant {@code tool_calls}、{@code role=tool} 结果、
 *       多 {@link Content} 用户消息）
 *   <li>{@link ToolSpecification} → {@code tools[]}
 *   <li>{@link ToolChoice} → {@code tool_choice}
 *   <li>{@code tool_calls[]} → {@link ToolExecutionRequest}
 * </ul>
 *
 * <p>与 OpenAI 官方协议的差异（均已在真实 Xinference 实例上验证）：
 *
 * <ul>
 *   <li>函数调用仍是标准 {@code tools}/{@code tool_calls} 形态，无需私有字段；
 *   <li>推理开关额外支持 {@code reasoning_effort} 与 {@code chat_template_kwargs.enable_thinking}；
 *   <li>思考内容可能出现在 {@code reasoning_content} 或 {@code thinking}；
 *   <li>响应可能带 {@code timings}/{@code system_fingerprint} 等 llama.cpp 系字段。
 * </ul>
 *
 * @author changlu
 * @since 2026-12-22
 */
final class XinferenceProtocol {

    private XinferenceProtocol() {}

    // ==================== 请求侧：消息序列化 ====================

    static List<Map<String, Object>> serialize(List<ChatMessage> messages) {
        ArrayList<Map<String, Object>> result = new ArrayList<Map<String, Object>>(messages.size());
        for (ChatMessage message : messages) {
            if (message instanceof ToolExecutionResultMessage) {
                result.add(toolResultMessage((ToolExecutionResultMessage) message));
            } else if (message instanceof AiMessage
                    && ((AiMessage) message).hasToolExecutionRequests()) {
                result.add(assistantMessageWithToolCalls((AiMessage) message));
            } else if (message instanceof UserMessage && !((UserMessage) message).hasSingleText()) {
                result.add(multimodalUserMessage((UserMessage) message));
            } else {
                LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
                item.put("role", role(message.type()));
                item.put("content", message.text());
                result.add(item);
            }
        }
        return result;
    }

    /** 历史轮次里的 assistant 工具调用必须原样回传，否则模型无法把 tool 结果与调用对上。 */
    static Map<String, Object> assistantMessageWithToolCalls(AiMessage aiMessage) {
        LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("role", "assistant");
        item.put("content", aiMessage.text());
        List<Map<String, Object>> toolCalls = new ArrayList<Map<String, Object>>();
        for (ToolExecutionRequest toolExecutionRequest : aiMessage.toolExecutionRequests()) {
            LinkedHashMap<String, Object> toolCall = new LinkedHashMap<String, Object>();
            toolCall.put("id", toolExecutionRequest.id());
            toolCall.put("type", "function");
            LinkedHashMap<String, Object> function = new LinkedHashMap<String, Object>();
            function.put("name", toolExecutionRequest.name());
            function.put("arguments", emptyArgumentsIfNull(toolExecutionRequest.arguments()));
            toolCall.put("function", function);
            toolCalls.add(toolCall);
        }
        item.put("tool_calls", toolCalls);
        return item;
    }

    /** tool 结果以 {@code role=tool} + {@code tool_call_id} 回传，由 Xinference 交给模型模板渲染。 */
    static Map<String, Object> toolResultMessage(ToolExecutionResultMessage message) {
        LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("role", "tool");
        item.put("tool_call_id", message.id());
        item.put("content", message.text());
        return item;
    }

    static Map<String, Object> multimodalUserMessage(UserMessage message) {
        List<Content> contents = message.contents();
        ArrayList<Object> blocks = new ArrayList<Object>(contents.size());
        for (Content content : contents) {
            if (content instanceof TextContent) {
                LinkedHashMap<String, Object> block = new LinkedHashMap<String, Object>();
                block.put("type", "text");
                block.put("text", ((TextContent) content).text());
                blocks.add(block);
            } else if (content instanceof ImageContent) {
                blocks.add(imageBlock((ImageContent) content));
            } else {
                // 显式失败：静默丢弃会让模型「看不到图」且无从排查
                throw new IllegalArgumentException(
                        "Unsupported chat content type: " + content.type());
            }
        }
        LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("role", "user");
        if (message.name() != null) {
            item.put("name", message.name());
        }
        item.put("content", blocks);
        return item;
    }

    private static Map<String, Object> imageBlock(ImageContent content) {
        LinkedHashMap<String, Object> imageUrl = new LinkedHashMap<String, Object>();
        imageUrl.put("url", content.isUrl() ? content.url() : content.toDataUri());
        if (content.detailLevel() != ImageContent.DetailLevel.AUTO) {
            imageUrl.put("detail", content.detailLevel().name().toLowerCase(Locale.ROOT));
        }
        LinkedHashMap<String, Object> block = new LinkedHashMap<String, Object>();
        block.put("type", "image_url");
        block.put("image_url", imageUrl);
        return block;
    }

    static String role(ChatMessageType type) {
        if (type == ChatMessageType.SYSTEM) return "system";
        if (type == ChatMessageType.USER) return "user";
        if (type == ChatMessageType.AI) return "assistant";
        throw new IllegalArgumentException("Unsupported message type: " + type);
    }

    // ==================== 请求侧：工具声明 ====================

    static List<Map<String, Object>> serializeTools(List<ToolSpecification> tools) {
        ArrayList<Map<String, Object>> result = new ArrayList<Map<String, Object>>(tools.size());
        for (ToolSpecification tool : tools) {
            LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("type", "function");
            LinkedHashMap<String, Object> function = new LinkedHashMap<String, Object>();
            function.put("name", tool.name());
            if (tool.description() != null) {
                function.put("description", tool.description());
            }
            if (tool.parameters() != null) {
                function.put("parameters", tool.parameters().toMap());
            }
            if (tool.strict() != null) {
                function.put("strict", tool.strict());
            }
            item.put("function", function);
            result.add(item);
        }
        return result;
    }

    static Object toolChoice(ChatRequestParameters parameters) {
        ToolChoice toolChoice = parameters.toolChoice();
        if (toolChoice == null) {
            return null;
        }
        switch (toolChoice) {
            case NONE:
                return "none";
            case REQUIRED:
                return "required";
            case AUTO:
                return "auto";
            case SPECIFIC:
                LinkedHashMap<String, Object> specific = new LinkedHashMap<String, Object>();
                specific.put("type", "function");
                LinkedHashMap<String, Object> function = new LinkedHashMap<String, Object>();
                function.put("name", parameters.toolChoiceName());
                specific.put("function", function);
                return specific;
            default:
                return null;
        }
    }

    // ==================== 响应侧：工具调用解析 ====================

    /**
     * 把 {@code tool_calls} 数组（非流式 message 或流式 delta）解析为归一化的 {@link ToolExecutionRequest}。
     *
     * @param toolCalls 原始 JSON 数组，可为 {@code null}
     * @return 解析结果，永不为 {@code null}
     */
    static List<ToolExecutionRequest> parseToolCalls(List<Object> toolCalls) {
        ArrayList<ToolExecutionRequest> result = new ArrayList<ToolExecutionRequest>();
        if (toolCalls == null) {
            return result;
        }
        for (Object toolCallValue : toolCalls) {
            Map<String, Object> toolCall = Json.object(toolCallValue);
            if (toolCall == null) {
                continue;
            }
            Map<String, Object> function = Json.object(toolCall.get("function"));
            if (function == null) {
                continue;
            }
            result.add(
                    ToolExecutionRequest.builder()
                            .id(Json.string(toolCall.get("id")))
                            .name(Json.string(function.get("name")))
                            .arguments(emptyArgumentsIfNull(Json.string(function.get("arguments"))))
                            .build());
        }
        return result;
    }

    /**
     * 提取文本内容，兼容 {@code String}、content block 数组与 {@code null}。
     *
     * @param content 原始 {@code content} 值
     * @return 拼接后的文本；缺失时返回 {@code ""}
     */
    static String extractContent(Object content) {
        if (content == null) return "";
        if (content instanceof String) return (String) content;
        List<Object> blocks = Json.array(content);
        if (blocks == null) return String.valueOf(content);
        StringBuilder result = new StringBuilder();
        for (Object blockValue : blocks) {
            Map<String, Object> block = Json.object(blockValue);
            if (block == null) continue;
            Object text = block.get("text");
            if (text != null) result.append(String.valueOf(text));
        }
        return result.toString();
    }

    /**
     * Xinference 关闭思考时仍可能在 delta 里给出 {@code "content": null}，此处做统一判空。
     *
     * @param content 原始 {@code content} 值
     * @return 文本，可能为 {@code null}
     */
    static String extractNullableContent(Object content) {
        if (content == null) return null;
        String text = extractContent(content);
        return text.isEmpty() ? null : text;
    }

    /**
     * 读取思考内容：兼容 DeepSeek 系 {@code reasoning_content} 与部分实现的 {@code thinking}。
     *
     * @param container 消息对象或 delta 对象
     * @return 思考文本，缺失时为 {@code null}
     */
    static String extractThinking(Map<String, Object> container) {
        if (container == null) return null;
        String thinking = Json.string(container.get("reasoning_content"));
        if (thinking == null || thinking.isEmpty()) {
            thinking = Json.string(container.get("thinking"));
        }
        return thinking == null || thinking.isEmpty() ? null : thinking;
    }

    private static String emptyArgumentsIfNull(String arguments) {
        return arguments == null ? "{}" : arguments;
    }
}
