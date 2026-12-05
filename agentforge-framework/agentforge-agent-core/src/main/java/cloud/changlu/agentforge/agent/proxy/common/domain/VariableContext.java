package cloud.changlu.agentforge.agent.proxy.common.domain;

import cloud.changlu.agentforge.model.chat.message.ChatMessage;

import java.util.*;

/** 变量上下文 包含变量映射和消息列表，用于提示词渲染和消息构建 */
public class VariableContext {

    /** 用于模板渲染的变量映射 */
    private Map<String, Object> variables = new HashMap<>();

    /** 构建的消息列表 */
    private List<ChatMessage> messages = new ArrayList<>();

    public VariableContext() {}

    public VariableContext(Map<String, Object> variables, List<ChatMessage> messages) {
        this.variables = variables != null ? variables : new HashMap<>();
        this.messages = messages != null ? messages : new ArrayList<>();
    }

    public Map<String, Object> getVariables() {
        return variables;
    }

    public void setVariables(Map<String, Object> variables) {
        this.variables = variables;
    }

    public List<ChatMessage> getMessages() {
        return messages;
    }

    public void setMessages(List<ChatMessage> messages) {
        this.messages = messages;
    }

    /** 添加变量 */
    public void addVariable(String key, Object value) {
        this.variables.put(key, value);
    }

    /** 添加消息 */
    public void addMessage(ChatMessage message) {
        this.messages.add(message);
    }

    /** 添加所有消息 */
    public void addAllMessages(List<ChatMessage> messages) {
        this.messages.addAll(messages);
    }

    /** 合并另一个上下文 */
    public void merge(VariableContext other) {
        if (other != null) {
            this.variables.putAll(other.getVariables());
            this.messages.addAll(other.getMessages());
        }
    }

    @Override
    public String toString() {
        return "VariableContext{" + "variables=" + variables + ", messages=" + messages + '}';
    }
}
