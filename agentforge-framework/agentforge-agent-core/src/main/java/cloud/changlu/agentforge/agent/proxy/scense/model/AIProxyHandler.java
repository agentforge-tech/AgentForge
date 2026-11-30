package cloud.changlu.agentforge.agent.proxy.scense.model;

import cloud.changlu.agentforge.agent.exception.AgentException;
import cloud.changlu.agentforge.agent.proxy.common.AIProxySupport;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AICall;
import cloud.changlu.agentforge.agent.proxy.common.domain.AICallLogInfo;
import cloud.changlu.agentforge.agent.proxy.common.domain.VariableContext;
import cloud.changlu.agentforge.agent.retry.AiCallRetrySupport;
import cloud.changlu.agentforge.model.chat.ChatModel;
import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.message.ChatMessage;
import cloud.changlu.agentforge.model.chat.message.SystemMessage;
import cloud.changlu.agentforge.model.chat.message.UserMessage;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Invocation handler for provider-neutral model proxies. */
public final class AIProxyHandler implements InvocationHandler {

    private static final Logger LOG = Logger.getLogger(AIProxyHandler.class.getName());
    private final ChatModel chatModel;

    public AIProxyHandler(ChatModel chatModel) {
        this.chatModel = Objects.requireNonNull(chatModel, "ChatModel cannot be null");
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (method.getDeclaringClass() == Object.class) return method.invoke(this, args);
        AICall aiCall = method.getAnnotation(AICall.class);
        if (aiCall == null)
            throw new IllegalStateException(
                    "Method " + method.getName() + " must be annotated with @AICall");

        List<ChatMessage> messages = buildPrompt(aiCall, method, args);
        AICallLogInfo logInfo =
                new AICallLogInfo(
                        method.getDeclaringClass().getSimpleName(),
                        method.getName(),
                        args,
                        messages.toString(),
                        null);
        try {
            return AiCallRetrySupport.execute(
                    () -> {
                        try {
                            ChatResponse response =
                                    chatModel.chat(
                                            ChatRequest.builder().messages(messages).build());
                            AiMessage aiMessage = response.aiMessage();
                            String text = aiMessage == null ? null : aiMessage.text();
                            logInfo.setAiResponse(text);
                            if (method.getReturnType() != String.class
                                    && method.getReturnType() != void.class) {
                                logInfo.setJsonResponse(
                                        AIProxySupport.extractJsonFromResponse(text));
                            }
                            return AIProxySupport.processResponse(text, method);
                        } catch (RuntimeException e) {
                            logInfo.setException(e);
                            throw e;
                        }
                    },
                    aiCall.retryCount(),
                    aiCall.retryInterval());
        } catch (RuntimeException e) {
            logInfo.setException(e);
            LOG.log(Level.FINE, logInfo.toString(), e);
            throw new AgentException("model proxy invoke error: " + e.getMessage(), e);
        }
    }

    private List<ChatMessage> buildPrompt(AICall aiCall, Method method, Object[] args) {
        VariableContext context = AIProxySupport.buildVariables(args, method.getParameters());
        Map<String, Object> variables = context.getVariables();
        List<ChatMessage> messages = new ArrayList<ChatMessage>();
        if (aiCall.systemPrompt() != null && !aiCall.systemPrompt().trim().isEmpty()) {
            messages.add(
                    SystemMessage.from(
                            AIProxySupport.renderTemplate(aiCall.systemPrompt(), variables)));
        }
        if (context.getMessages() != null) messages.addAll(context.getMessages());
        String userMessage = buildUserMessage(aiCall, method, variables);
        if (userMessage != null && !userMessage.trim().isEmpty())
            messages.add(UserMessage.from(userMessage));
        if (messages.isEmpty()) messages.add(UserMessage.from(""));
        return messages;
    }

    private String buildUserMessage(AICall aiCall, Method method, Map<String, Object> variables) {
        StringBuilder content = new StringBuilder();
        Class<?> returnType = method.getReturnType();
        if (returnType != String.class && returnType != void.class) {
            String schema = AIProxySupport.resolveSchemaDescription(aiCall, method);
            if (schema != null && !schema.isEmpty()) content.append(schema).append("\n\n");
        }
        if (aiCall.question() != null && !aiCall.question().trim().isEmpty()) {
            content.append("需求问题：\n")
                    .append(AIProxySupport.renderTemplate(aiCall.question(), variables))
                    .append("\n\n");
        }
        if (returnType != String.class && returnType != void.class)
            content.append("请只返回JSON数据，不要包含其他任何文本。");
        return content.toString();
    }
}
