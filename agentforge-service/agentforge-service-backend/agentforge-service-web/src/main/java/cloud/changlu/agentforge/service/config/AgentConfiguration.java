package cloud.changlu.agentforge.service.config;

import cloud.changlu.agentforge.service.modules.agent.interrupt.AgentInterruptEventContentFactory;
import cloud.changlu.agentforge.service.modules.agent.middleware.ServiceStreamingMiddleware;
import cloud.changlu.agentforge.service.modules.agent.middleware.SessionLifecycleMiddleware;
import cloud.changlu.agentforge.service.modules.agent.runtime.context.ServiceAgentContextAccessor;
import cloud.changlu.agentforge.service.modules.session.dao.AgentSessionMapper;
import cloud.changlu.agentforge.service.modules.session.dao.AgentSessionMessageMapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentConfiguration {

    @Bean
    public ServiceStreamingMiddleware serviceStreamingMiddleware(
            SessionLifecycleMiddleware lifecycleMiddleware,
            AgentInterruptEventContentFactory interruptContentFactory) {
        return new ServiceStreamingMiddleware(lifecycleMiddleware, interruptContentFactory);
    }

    @Bean
    public SessionLifecycleMiddleware sessionLifecycleMiddleware(
            AgentSessionMapper agentSessionMapper,
            AgentSessionMessageMapper agentSessionMessageMapper,
            ObjectMapper objectMapper,
            ServiceAgentContextAccessor contextAccessor) {
        return new SessionLifecycleMiddleware(
                agentSessionMapper, agentSessionMessageMapper, objectMapper, contextAccessor);
    }
}
