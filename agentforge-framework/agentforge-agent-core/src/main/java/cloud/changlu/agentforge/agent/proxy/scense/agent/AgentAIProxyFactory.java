package cloud.changlu.agentforge.agent.proxy.scense.agent;

import cloud.changlu.agentforge.agent.ReActAgent;

import java.lang.reflect.Proxy;

/** Creates Java interface proxies backed by a ReAct agent. */
public final class AgentAIProxyFactory {
    private AgentAIProxyFactory() {}

    @SuppressWarnings("unchecked")
    public static <T> T create(Class<T> interfaceClass, ReActAgent reActAgent) {
        if (!interfaceClass.isInterface())
            throw new IllegalArgumentException("Target class must be an interface");
        return (T)
                Proxy.newProxyInstance(
                        interfaceClass.getClassLoader(),
                        new Class<?>[] {interfaceClass},
                        new AgentAIProxyHandler(reActAgent));
    }
}
