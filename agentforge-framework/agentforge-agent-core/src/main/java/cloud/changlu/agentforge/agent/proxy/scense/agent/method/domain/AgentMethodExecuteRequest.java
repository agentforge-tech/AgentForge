package cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain;

import cloud.changlu.agentforge.agent.ReActAgent;

import java.util.Map;

/** Request for one runtime-configured agent method execution. */
public class AgentMethodExecuteRequest {
    private ReActAgent reActAgent;
    private AgentMethodDefinition methodDefinition;
    private String sessionId;
    private Map<String, Object> inputValues;

    public AgentMethodExecuteRequest() {}

    public AgentMethodExecuteRequest(
            ReActAgent a, AgentMethodDefinition d, String s, Map<String, Object> i) {
        reActAgent = a;
        methodDefinition = d;
        sessionId = s;
        inputValues = i;
    }

    public ReActAgent getReActAgent() {
        return reActAgent;
    }

    public void setReActAgent(ReActAgent v) {
        reActAgent = v;
    }

    public AgentMethodDefinition getMethodDefinition() {
        return methodDefinition;
    }

    public void setMethodDefinition(AgentMethodDefinition v) {
        methodDefinition = v;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String v) {
        sessionId = v;
    }

    public Map<String, Object> getInputValues() {
        return inputValues;
    }

    public void setInputValues(Map<String, Object> v) {
        inputValues = v;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final AgentMethodExecuteRequest value = new AgentMethodExecuteRequest();

        public Builder reActAgent(ReActAgent v) {
            value.setReActAgent(v);
            return this;
        }

        public Builder methodDefinition(AgentMethodDefinition v) {
            value.setMethodDefinition(v);
            return this;
        }

        public Builder sessionId(String v) {
            value.setSessionId(v);
            return this;
        }

        public Builder inputValues(Map<String, Object> v) {
            value.setInputValues(v);
            return this;
        }

        public AgentMethodExecuteRequest build() {
            return value;
        }
    }
}
