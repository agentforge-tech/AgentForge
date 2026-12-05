package cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain;

import cloud.changlu.agentforge.agent.enums.AgentRunState;
import cloud.changlu.agentforge.agent.enums.ChatResultState;

/** Result of one runtime-configured agent method execution. */
public class AgentMethodExecuteResult {
    private String sessionId;
    private String question;
    private Object structuredResult;
    private String rawAnswer;
    private ChatResultState chatResultState;
    private AgentRunState runState;

    public AgentMethodExecuteResult() {}

    public AgentMethodExecuteResult(
            String s, String q, Object r, String raw, ChatResultState c, AgentRunState state) {
        sessionId = s;
        question = q;
        structuredResult = r;
        rawAnswer = raw;
        chatResultState = c;
        runState = state;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String v) {
        sessionId = v;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String v) {
        question = v;
    }

    public Object getStructuredResult() {
        return structuredResult;
    }

    public void setStructuredResult(Object v) {
        structuredResult = v;
    }

    public String getRawAnswer() {
        return rawAnswer;
    }

    public void setRawAnswer(String v) {
        rawAnswer = v;
    }

    public ChatResultState getChatResultState() {
        return chatResultState;
    }

    public void setChatResultState(ChatResultState v) {
        chatResultState = v;
    }

    public AgentRunState getRunState() {
        return runState;
    }

    public void setRunState(AgentRunState v) {
        runState = v;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final AgentMethodExecuteResult value = new AgentMethodExecuteResult();

        public Builder sessionId(String v) {
            value.setSessionId(v);
            return this;
        }

        public Builder question(String v) {
            value.setQuestion(v);
            return this;
        }

        public Builder structuredResult(Object v) {
            value.setStructuredResult(v);
            return this;
        }

        public Builder rawAnswer(String v) {
            value.setRawAnswer(v);
            return this;
        }

        public Builder chatResultState(ChatResultState v) {
            value.setChatResultState(v);
            return this;
        }

        public Builder runState(AgentRunState v) {
            value.setRunState(v);
            return this;
        }

        public AgentMethodExecuteResult build() {
            return value;
        }
    }
}
