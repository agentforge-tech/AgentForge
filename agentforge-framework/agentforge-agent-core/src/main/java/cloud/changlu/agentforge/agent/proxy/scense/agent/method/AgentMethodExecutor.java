package cloud.changlu.agentforge.agent.proxy.scense.agent.method;

import cloud.changlu.agentforge.agent.ReActAgent;
import cloud.changlu.agentforge.agent.domain.req.AgentRequest;
import cloud.changlu.agentforge.agent.domain.vo.ChatResult;
import cloud.changlu.agentforge.agent.enums.AgentRunState;
import cloud.changlu.agentforge.agent.exception.AgentException;
import cloud.changlu.agentforge.agent.proxy.common.AIProxySupport;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain.AgentMethodDataType;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain.AgentMethodDefinition;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain.AgentMethodExecuteRequest;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain.AgentMethodExecuteResult;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain.AgentMethodParameter;
import cloud.changlu.agentforge.model.internal.json.Json;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Executes a runtime-configured method definition against a ReAct agent. */
public final class AgentMethodExecutor {

    public AgentMethodExecuteResult execute(AgentMethodExecuteRequest request) {
        if (request == null
                || request.getReActAgent() == null
                || request.getMethodDefinition() == null) {
            throw new AgentException(
                    "AgentMethodExecuteRequest, reActAgent and methodDefinition are required");
        }
        AgentMethodDefinition definition = request.getMethodDefinition();
        Map<String, Object> inputs =
                normalizeInputs(definition.getInputParameters(), request.getInputValues());
        String sessionId =
                request.getSessionId() == null || request.getSessionId().trim().isEmpty()
                        ? "agent_method_" + UUID.randomUUID().toString().replace("-", "")
                        : request.getSessionId();
        String question = buildQuestion(definition, inputs);
        ReActAgent agent = request.getReActAgent();
        ChatResult result =
                agent.run(AgentRequest.builder().memoryId(sessionId).question(question).build());
        AgentRunState runState =
                result.getRunState() == null ? AgentRunState.SUCCESS : result.getRunState();
        Object structured =
                runState.isSuccess()
                        ? parseOutput(result.getRes(), definition.getOutputParameters())
                        : "";
        return AgentMethodExecuteResult.builder()
                .sessionId(sessionId)
                .question(result.getQuestion())
                .rawAnswer(result.getRes())
                .structuredResult(structured)
                .chatResultState(result.getChatResultState())
                .runState(runState)
                .build();
    }

    private Map<String, Object> normalizeInputs(
            List<AgentMethodParameter> specs, Map<String, Object> raw) {
        Map<String, Object> safe = raw == null ? Collections.<String, Object>emptyMap() : raw;
        Map<String, Object> normalized = new LinkedHashMap<String, Object>();
        if (specs == null || specs.isEmpty()) {
            normalized.putAll(safe);
            return normalized;
        }
        for (AgentMethodParameter parameter : specs) {
            Object value = safe.get(parameter.getParamName());
            if (value == null
                    && parameter.getDefaultValue() != null
                    && !parameter.getDefaultValue().isEmpty()) value = parameter.getDefaultValue();
            if (value == null) {
                if (parameter.isRequired())
                    throw new AgentException(
                            "required input parameter is missing: " + parameter.getParamName());
                normalized.put(parameter.getParamName(), null);
            } else
                normalized.put(
                        parameter.getParamName(),
                        normalizeValue(value, parameter.getDataType(), parameter.getParamName()));
        }
        for (Map.Entry<String, Object> entry : safe.entrySet())
            if (!normalized.containsKey(entry.getKey()))
                normalized.put(entry.getKey(), entry.getValue());
        return normalized;
    }

    private Object normalizeValue(Object value, AgentMethodDataType type, String name) {
        AgentMethodDataType effective = type == null ? AgentMethodDataType.STRING : type;
        try {
            switch (effective) {
                case STRING:
                    return String.valueOf(value);
                case INTEGER:
                    return value instanceof Number
                            ? ((Number) value).intValue()
                            : Integer.valueOf(String.valueOf(value));
                case NUMBER:
                    return value instanceof Number
                            ? ((Number) value).doubleValue()
                            : Double.valueOf(String.valueOf(value));
                case BOOLEAN:
                    return value instanceof Boolean
                            ? value
                            : Boolean.valueOf(String.valueOf(value));
                case ARRAY:
                    Object array = value instanceof String ? Json.parse((String) value) : value;
                    if (!(array instanceof List))
                        throw new AgentException(
                                "array parameter must be a List or JSON array: " + name);
                    return array;
                case OBJECT:
                    Object object = value instanceof String ? Json.parse((String) value) : value;
                    if (!(object instanceof Map))
                        throw new AgentException(
                                "object parameter must be a Map or JSON object: " + name);
                    return object;
                default:
                    return value;
            }
        } catch (RuntimeException e) {
            throw new AgentException("input parameter convert error: " + name, e);
        }
    }

    private String buildQuestion(AgentMethodDefinition definition, Map<String, Object> variables) {
        StringBuilder result = new StringBuilder();
        if (definition.getDescription() != null && !definition.getDescription().trim().isEmpty())
            result.append("任务说明：\n").append(definition.getDescription()).append("\n\n");
        if (definition.getPromptTemplate() != null
                && !definition.getPromptTemplate().trim().isEmpty())
            result.append("需求问题：\n")
                    .append(
                            AIProxySupport.renderTemplate(
                                    definition.getPromptTemplate(), variables));
        List<AgentMethodParameter> outputs = definition.getOutputParameters();
        if (outputs != null && !outputs.isEmpty())
            result.append("\n\n")
                    .append(outputInstruction(outputs))
                    .append("\n\n请只返回JSON数据，不要包含其他任何文本。");
        String question = result.toString().trim();
        if (question.isEmpty()) throw new AgentException("agent method question is empty");
        return question;
    }

    private String outputInstruction(List<AgentMethodParameter> parameters) {
        StringBuilder result = new StringBuilder("请严格按照以下JSON格式返回数据：\n字段说明：\n");
        for (AgentMethodParameter parameter : parameters) {
            result.append("- ")
                    .append(parameter.getParamName())
                    .append(" (")
                    .append(label(parameter.getDataType()))
                    .append("): ")
                    .append(parameter.getDescription() == null ? "无" : parameter.getDescription())
                    .append("\n");
        }
        Map<String, Object> example = new LinkedHashMap<String, Object>();
        for (AgentMethodParameter parameter : parameters)
            example.put(parameter.getParamName(), example(parameter));
        return result.append("\n示例格式：\n").append(Json.stringify(example)).toString();
    }

    private String label(AgentMethodDataType type) {
        if (type == null) return "字符串";
        switch (type) {
            case INTEGER:
                return "整数";
            case NUMBER:
                return "数字";
            case BOOLEAN:
                return "布尔值";
            case ARRAY:
                return "数组";
            case OBJECT:
                return "对象";
            default:
                return "字符串";
        }
    }

    private Object example(AgentMethodParameter parameter) {
        if (parameter.getExampleValue() != null && !parameter.getExampleValue().isEmpty()) {
            try {
                return Json.parse(parameter.getExampleValue());
            } catch (RuntimeException ignored) {
                return parameter.getExampleValue();
            }
        }
        AgentMethodDataType type =
                parameter.getDataType() == null
                        ? AgentMethodDataType.STRING
                        : parameter.getDataType();
        switch (type) {
            case INTEGER:
                return 123;
            case NUMBER:
                return 12.34;
            case BOOLEAN:
                return true;
            case ARRAY:
                return Collections.singletonList("示例项");
            case OBJECT:
                return new LinkedHashMap<String, Object>();
            default:
                return "示例内容";
        }
    }

    private Object parseOutput(String raw, List<AgentMethodParameter> outputs) {
        if (outputs == null || outputs.isEmpty()) return raw;
        try {
            Object parsed =
                    AIProxySupport.readJsonValue(
                            AIProxySupport.extractJsonFromResponse(raw), null, Object.class);
            if (!(parsed instanceof Map))
                throw new AgentException("output should be a JSON object");
            validate((Map<?, ?>) parsed, outputs);
            return parsed;
        } catch (AgentException e) {
            throw e;
        } catch (Exception e) {
            throw new AgentException("agent method output parse error", e);
        }
    }

    private void validate(Map<?, ?> object, List<AgentMethodParameter> outputs) {
        for (AgentMethodParameter parameter : outputs) {
            Object value = object.get(parameter.getParamName());
            if (value == null) {
                if (parameter.isRequired())
                    throw new AgentException(
                            "output required field missing: " + parameter.getParamName());
                continue;
            }
            AgentMethodDataType type =
                    parameter.getDataType() == null
                            ? AgentMethodDataType.STRING
                            : parameter.getDataType();
            boolean valid =
                    type == AgentMethodDataType.STRING
                            ? value instanceof String
                            : type == AgentMethodDataType.INTEGER
                                    ? value instanceof Number
                                    : type == AgentMethodDataType.NUMBER
                                            ? value instanceof Number
                                            : type == AgentMethodDataType.BOOLEAN
                                                    ? value instanceof Boolean
                                                    : type == AgentMethodDataType.ARRAY
                                                            ? value instanceof List
                                                            : value instanceof Map;
            if (!valid)
                throw new AgentException("output field type mismatch: " + parameter.getParamName());
        }
    }
}
