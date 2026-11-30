package cloud.changlu.agentforge.agent.proxy.scense.agent;

import cloud.changlu.agentforge.agent.ReActAgent;
import cloud.changlu.agentforge.agent.domain.req.AgentRequest;
import cloud.changlu.agentforge.agent.domain.vo.ChatResult;
import cloud.changlu.agentforge.agent.exception.AgentException;
import cloud.changlu.agentforge.agent.proxy.common.AIProxySupport;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AICall;
import cloud.changlu.agentforge.agent.proxy.common.domain.VariableContext;
import cloud.changlu.agentforge.agent.retry.AiCallRetrySupport;
import cloud.changlu.agentforge.model.chat.message.ChatMessage;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Invocation handler for interfaces backed by AgentForge's ReActAgent. */
public final class AgentAIProxyHandler implements InvocationHandler {
    private final ReActAgent reActAgent;

    public AgentAIProxyHandler(ReActAgent reActAgent) {
        this.reActAgent = Objects.requireNonNull(reActAgent, "ReActAgent cannot be null");
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (method.getDeclaringClass() == Object.class) return method.invoke(this, args);
        AICall aiCall = method.getAnnotation(AICall.class);
        if (aiCall == null)
            throw new IllegalStateException(
                    "Method " + method.getName() + " must be annotated with @AICall");
        VariableContext context = AIProxySupport.buildVariables(args, method.getParameters());
        String sessionId = resolveSessionId(method.getParameters(), args);
        String question = buildQuestion(aiCall, context.getVariables(), method);
        List<ChatMessage> history =
                new ArrayList<ChatMessage>(
                        reActAgent.getChatMemoryProvider().get(sessionId).messages());
        final int[] attempt = new int[] {0};
        try {
            return AiCallRetrySupport.execute(
                    () -> {
                        String attemptSessionId = attemptSessionId(sessionId, attempt[0]++);
                        restoreHistory(attemptSessionId, history);
                        ChatResult result =
                                reActAgent.run(
                                        AgentRequest.builder()
                                                .memoryId(attemptSessionId)
                                                .question(question)
                                                .build());
                        if (result.getRunState() != null && !result.getRunState().isSuccess()) {
                            throw new AgentException("agent run failed: " + result.getRunState());
                        }
                        return AIProxySupport.processResponse(result.getRes(), method);
                    },
                    aiCall.retryCount(),
                    aiCall.retryInterval());
        } catch (RuntimeException e) {
            throw new AgentException("agent proxy invoke error: " + e.getMessage(), e);
        }
    }

    private String buildQuestion(AICall aiCall, Map<String, Object> variables, Method method) {
        StringBuilder question = new StringBuilder();
        if (!aiCall.systemPrompt().trim().isEmpty())
            question.append("系统提示词：\n")
                    .append(AIProxySupport.renderTemplate(aiCall.systemPrompt(), variables))
                    .append("\n\n");
        if (!aiCall.question().trim().isEmpty())
            question.append("需求问题：\n")
                    .append(AIProxySupport.renderTemplate(aiCall.question(), variables));
        Class<?> returnType = method.getReturnType();
        if (returnType != String.class && returnType != void.class) {
            String schema = AIProxySupport.resolveSchemaDescription(aiCall, method);
            if (schema == null || schema.isEmpty()) schema = scalarSchema(returnType);
            if (!schema.isEmpty())
                question.append("\n\n").append(schema).append("\n\n请只返回JSON数据，不要包含其他任何文本。");
        }
        String result = question.toString().trim();
        if (result.isEmpty()) throw new AgentException("agent proxy question is empty");
        return result;
    }

    private String scalarSchema(Class<?> type) {
        if (type == Integer.class || type == int.class) return "请直接返回一个JSON整数，例如：123";
        if (type == Long.class || type == long.class) return "请直接返回一个JSON长整数，例如：123456";
        if (type == Double.class
                || type == double.class
                || type == Float.class
                || type == float.class) return "请直接返回一个JSON数字，例如：12.34";
        if (type == Boolean.class || type == boolean.class) return "请直接返回一个JSON布尔值，例如：true";
        return "";
    }

    private String resolveSessionId(Parameter[] parameters, Object[] args) {
        Object[] safeArgs = args == null ? new Object[0] : args;
        for (int i = 0; i < parameters.length; i++) {
            String name = AIProxySupport.getParameterName(parameters[i]);
            Object value = i < safeArgs.length ? safeArgs[i] : null;
            if (("sessionId".equals(name) || "memoryId".equals(name))
                    && value instanceof String
                    && !((String) value).trim().isEmpty()) return (String) value;
        }
        return "agent_proxy_" + UUID.randomUUID().toString().replace("-", "");
    }

    private String attemptSessionId(String base, int attempt) {
        return attempt == 0 ? base : base + "__retry_" + attempt;
    }

    private void restoreHistory(String sessionId, List<ChatMessage> history) {
        if (history == null || history.isEmpty()) return;
        reActAgent.clearContext(sessionId);
        for (ChatMessage message : history)
            reActAgent.getChatMemoryProvider().get(sessionId).add(message);
    }
}
