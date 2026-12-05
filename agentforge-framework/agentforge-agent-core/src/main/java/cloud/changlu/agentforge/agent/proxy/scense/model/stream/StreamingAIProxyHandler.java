package cloud.changlu.agentforge.agent.proxy.scense.model.stream;

import cloud.changlu.agentforge.agent.proxy.common.AIProxySupport;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AICall;
import cloud.changlu.agentforge.agent.proxy.common.domain.VariableContext;
import cloud.changlu.agentforge.model.chat.StreamingChatModel;
import cloud.changlu.agentforge.model.chat.message.ChatMessage;
import cloud.changlu.agentforge.model.chat.message.SystemMessage;
import cloud.changlu.agentforge.model.chat.message.UserMessage;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.chat.response.StreamingChatResponseHandler;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Streaming model proxy; the last method argument must be a {@link StreamingCallback}. */
public final class StreamingAIProxyHandler implements InvocationHandler {

    private final StreamingChatModel streamingChatModel;

    public StreamingAIProxyHandler(StreamingChatModel streamingChatModel) {
        this.streamingChatModel =
                Objects.requireNonNull(streamingChatModel, "StreamingChatModel cannot be null");
    }

    @Override
    @SuppressWarnings("rawtypes")
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (method.getDeclaringClass() == Object.class) return method.invoke(this, args);
        AICall aiCall = method.getAnnotation(AICall.class);
        if (aiCall == null)
            throw new IllegalStateException(
                    "Method " + method.getName() + " must be annotated with @AICall");
        Parameter[] parameters = method.getParameters();
        if (parameters.length == 0
                || !StreamingCallback.class.isAssignableFrom(
                        parameters[parameters.length - 1].getType())) {
            throw new IllegalArgumentException(
                    "Streaming methods must have StreamingCallback as the last parameter");
        }
        Object[] safeArgs = args == null ? new Object[0] : args;
        StreamingCallback callback =
                (StreamingCallback) (safeArgs.length == 0 ? null : safeArgs[safeArgs.length - 1]);
        if (callback == null)
            throw new IllegalArgumentException("StreamingCallback parameter is required");
        Object[] promptArgs = new Object[parameters.length - 1];
        System.arraycopy(safeArgs, 0, promptArgs, 0, Math.min(promptArgs.length, safeArgs.length));
        List<ChatMessage> messages = buildMessages(aiCall, method, promptArgs, parameters);
        streamingChatModel.chat(
                messages,
                new StreamingChatResponseHandler() {
                    @Override
                    public void onPartialResponse(String partialResponse) {
                        callback.onNext(partialResponse);
                    }

                    @Override
                    public void onCompleteResponse(ChatResponse completeResponse) {
                        callback.onComplete();
                    }

                    @Override
                    public void onError(Throwable error) {
                        callback.onError(error);
                    }
                });
        return null;
    }

    private List<ChatMessage> buildMessages(
            AICall aiCall, Method method, Object[] args, Parameter[] parameters) {
        Parameter[] promptParameters = new Parameter[parameters.length - 1];
        System.arraycopy(parameters, 0, promptParameters, 0, promptParameters.length);
        VariableContext context = AIProxySupport.buildVariables(args, promptParameters);
        Map<String, Object> variables = context.getVariables();
        List<ChatMessage> messages = new ArrayList<ChatMessage>();
        if (!aiCall.systemPrompt().trim().isEmpty())
            messages.add(
                    SystemMessage.from(
                            AIProxySupport.renderTemplate(aiCall.systemPrompt(), variables)));
        if (context.getMessages() != null) messages.addAll(context.getMessages());
        String question =
                aiCall.question() == null
                        ? ""
                        : AIProxySupport.renderTemplate(aiCall.question(), variables);
        messages.add(
                UserMessage.from(
                        (question.isEmpty() ? "" : "问题：\n" + question + "\n\n")
                                + "请逐步输出你的回答，一次输出一部分内容。"));
        return messages;
    }
}
