package cloud.changlu.agentforge.agent.proxy.scense.model;

import cloud.changlu.agentforge.agent.proxy.scense.model.stream.StreamingAIProxyHandler;
import cloud.changlu.agentforge.model.chat.ChatModel;
import cloud.changlu.agentforge.model.chat.StreamingChatModel;

import java.lang.reflect.Proxy;

public final class AIProxyFactory {

    private AIProxyFactory() {}

    @SuppressWarnings("unchecked")
    public static <T> T createAiProxy(Class<T> interfaceClass, ChatModel chatModel) {
        if (!interfaceClass.isInterface()) {
            throw new IllegalArgumentException("Target class must be an interface");
        }

        return (T)
                Proxy.newProxyInstance(
                        interfaceClass.getClassLoader(),
                        new Class<?>[] {interfaceClass},
                        new AIProxyHandler(chatModel));
    }

    /** 创建支持回调式流式的AI代理 */
    @SuppressWarnings("unchecked")
    public static <T> T createAiStreamProxy(
            Class<T> interfaceClass, StreamingChatModel streamingChatModel) {
        if (!interfaceClass.isInterface()) {
            throw new IllegalArgumentException("Target must be an interface");
        }

        return (T)
                Proxy.newProxyInstance(
                        interfaceClass.getClassLoader(),
                        new Class<?>[] {interfaceClass},
                        new StreamingAIProxyHandler(streamingChatModel));
    }
}
