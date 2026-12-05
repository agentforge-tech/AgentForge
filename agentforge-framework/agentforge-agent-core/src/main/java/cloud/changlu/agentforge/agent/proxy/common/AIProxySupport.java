package cloud.changlu.agentforge.agent.proxy.common;

import cloud.changlu.agentforge.agent.exception.AgentException;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AICall;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AiParameterName;
import cloud.changlu.agentforge.agent.proxy.common.domain.VariableContext;
import cloud.changlu.agentforge.model.chat.message.ChatMessage;
import cloud.changlu.agentforge.model.internal.json.Json;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared support for the model and agent proxy scenes. */
public final class AIProxySupport {

    private static final Pattern TEMPLATE_PATTERN =
            Pattern.compile(
                    "\\{\\{\\s*([^{}]+?)\\s*}}|\\$\\{\\s*([^{}]+?)\\s*}|\\{\\s*([^{}]+?)\\s*}");

    private AIProxySupport() {}

    public static VariableContext buildVariables(Object[] args, Parameter[] parameters) {
        VariableContext context = new VariableContext();
        Map<String, Object> variables = new HashMap<String, Object>();
        List<ChatMessage> messages = new ArrayList<ChatMessage>();
        Object[] safeArgs = args == null ? new Object[0] : args;
        for (int i = 0; i < parameters.length; i++) {
            Object value = i < safeArgs.length ? safeArgs[i] : null;
            String name = getParameterName(parameters[i]);
            if (value instanceof ChatMessage) {
                messages.add((ChatMessage) value);
            } else if (value instanceof List
                    && !((List<?>) value).isEmpty()
                    && ((List<?>) value).get(0) instanceof ChatMessage) {
                for (Object item : (List<?>) value) {
                    if (item instanceof ChatMessage) messages.add((ChatMessage) item);
                }
            } else {
                variables.put(name, value == null ? "null" : renderValue(value));
            }
        }
        context.setVariables(variables);
        context.setMessages(messages);
        return context;
    }

    public static String getParameterName(Parameter parameter) {
        AiParameterName annotation = parameter.getAnnotation(AiParameterName.class);
        if (annotation != null && !annotation.value().trim().isEmpty()) return annotation.value();
        return parameter.getName();
    }

    /** Renders the common {name}, {{name}} and ${name} forms without a template dependency. */
    public static String renderTemplate(String template, Map<String, ?> variables) {
        if (template == null || template.isEmpty() || variables == null || variables.isEmpty())
            return template;
        Matcher matcher = TEMPLATE_PATTERN.matcher(template);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            if (key == null) key = matcher.group(2);
            if (key == null) key = matcher.group(3);
            key = key.trim();
            String replacement =
                    variables.containsKey(key) ? renderValue(variables.get(key)) : matcher.group(0);
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    public static String renderValue(Object value) {
        if (value == null) return "null";
        if (value instanceof String
                || value instanceof Number
                || value instanceof Boolean
                || value instanceof Character) {
            return String.valueOf(value);
        }
        if (value instanceof Map || value instanceof Collection || value.getClass().isArray())
            return Json.stringify(value);
        return String.valueOf(value);
    }

    public static String resolveSchemaDescription(AICall aiCall, java.lang.reflect.Method method) {
        if (aiCall != null && aiCall.jsonSchema() != null && !aiCall.jsonSchema().trim().isEmpty())
            return aiCall.jsonSchema();
        return JSONSchemaGenerator.generateSchemaDescription(method.getGenericReturnType());
    }

    public static Object processResponse(String response, java.lang.reflect.Method method) {
        return processResponse(
                response, method.getReturnType(), method.getGenericReturnType(), null);
    }

    /** Compatibility overload retained for callers migrated from AgentX. */
    public static Object processResponse(
            String response, java.lang.reflect.Method method, Object ignored) {
        return processResponse(response, method);
    }

    public static Object processResponse(String response, Class<?> returnType, Type genericType) {
        return processResponse(response, returnType, genericType, null);
    }

    /** Compatibility overload retained for callers migrated from AgentX. */
    public static Object processResponse(
            String response, Class<?> returnType, Type genericType, Object ignored) {
        if (returnType == String.class) return response;
        if (returnType == void.class || returnType == Void.class) return null;
        String json = extractJsonFromResponse(response);
        try {
            return readJsonValue(json, null, genericType);
        } catch (Exception e) {
            throw new AgentException("处理 AI 响应结果失败: " + e.getMessage() + "\n响应内容: " + response, e);
        }
    }

    public static Object readJsonValue(String json, Object ignored, Type targetType)
            throws Exception {
        Exception first;
        try {
            return convertValue(Json.parse(json), targetType);
        } catch (Exception e) {
            first = e;
        }
        String repaired = repairUnescapedQuotes(json);
        if (repaired.equals(json)) throw first;
        try {
            return convertValue(Json.parse(repaired), targetType);
        } catch (Exception ignoredAgain) {
            throw first;
        }
    }

    public static Object readJsonValue(String json, Object ignored, Class<?> targetType)
            throws Exception {
        return readJsonValue(json, ignored, (Type) targetType);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object convertValue(Object value, Type targetType) throws Exception {
        if (targetType instanceof WildcardType) {
            Type[] upper = ((WildcardType) targetType).getUpperBounds();
            return convertValue(value, upper.length == 0 ? Object.class : upper[0]);
        }
        if (targetType instanceof TypeVariable) return value;
        if (targetType instanceof GenericArrayType) {
            Type component = ((GenericArrayType) targetType).getGenericComponentType();
            List<?> values = value instanceof List ? (List<?>) value : new ArrayList<Object>();
            Object array = Array.newInstance(rawClass(component), values.size());
            for (int i = 0; i < values.size(); i++)
                Array.set(array, i, convertValue(values.get(i), component));
            return array;
        }
        if (targetType instanceof ParameterizedType) {
            ParameterizedType parameterized = (ParameterizedType) targetType;
            Type raw = parameterized.getRawType();
            Type[] args = parameterized.getActualTypeArguments();
            if (raw instanceof Class && Map.class.isAssignableFrom((Class<?>) raw)) {
                Map<?, ?> source =
                        value instanceof Map
                                ? (Map<?, ?>) value
                                : new LinkedHashMap<Object, Object>();
                Map<Object, Object> result = new LinkedHashMap<Object, Object>();
                for (Map.Entry<?, ?> entry : source.entrySet()) {
                    Object key =
                            args.length > 0
                                    ? convertValue(entry.getKey(), args[0])
                                    : entry.getKey();
                    Object item =
                            args.length > 1
                                    ? convertValue(entry.getValue(), args[1])
                                    : entry.getValue();
                    result.put(key, item);
                }
                return result;
            }
            if (raw instanceof Class && Collection.class.isAssignableFrom((Class<?>) raw)) {
                List<Object> result = new ArrayList<Object>();
                if (value instanceof List) {
                    for (Object item : (List<?>) value)
                        result.add(convertValue(item, args.length == 0 ? Object.class : args[0]));
                }
                return result;
            }
            return convertValue(value, raw);
        }
        if (!(targetType instanceof Class)) return value;
        Class<?> target = (Class<?>) targetType;
        if (value == null) return target.isPrimitive() ? primitiveDefault(target) : null;
        if (target == Object.class || target.isInstance(value)) return value;
        if (target == String.class) return String.valueOf(value);
        if (target == boolean.class || target == Boolean.class)
            return value instanceof Boolean ? value : Boolean.valueOf(String.valueOf(value));
        if (target == char.class || target == Character.class)
            return String.valueOf(value).charAt(0);
        if (target == byte.class || target == Byte.class) return number(value).byteValue();
        if (target == short.class || target == Short.class) return number(value).shortValue();
        if (target == int.class || target == Integer.class) return number(value).intValue();
        if (target == long.class || target == Long.class) return number(value).longValue();
        if (target == float.class || target == Float.class) return number(value).floatValue();
        if (target == double.class || target == Double.class) return number(value).doubleValue();
        if (target.isEnum())
            return Enum.valueOf((Class<? extends Enum>) target, String.valueOf(value));
        if (target.isArray()) {
            List<?> values = value instanceof List ? (List<?>) value : new ArrayList<Object>();
            Object array = Array.newInstance(target.getComponentType(), values.size());
            for (int i = 0; i < values.size(); i++)
                Array.set(array, i, convertValue(values.get(i), target.getComponentType()));
            return array;
        }
        if (Collection.class.isAssignableFrom(target) || Map.class.isAssignableFrom(target))
            return value;
        if (!(value instanceof Map))
            throw new IllegalArgumentException("Expected JSON object for " + target.getName());
        Constructor<?> constructor = target.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object instance = constructor.newInstance();
        Map<?, ?> source = (Map<?, ?>) value;
        for (Field field : allFields(target)) {
            if (Modifier.isStatic(field.getModifiers())
                    || Modifier.isFinal(field.getModifiers())
                    || !source.containsKey(field.getName())) continue;
            field.setAccessible(true);
            field.set(instance, convertValue(source.get(field.getName()), field.getGenericType()));
        }
        return instance;
    }

    private static Number number(Object value) {
        return value instanceof Number ? (Number) value : Double.valueOf(String.valueOf(value));
    }

    private static Object primitiveDefault(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        return null;
    }

    private static Class<?> rawClass(Type type) {
        if (type instanceof Class) return (Class<?>) type;
        if (type instanceof ParameterizedType)
            return (Class<?>) ((ParameterizedType) type).getRawType();
        return Object.class;
    }

    private static List<Field> allFields(Class<?> type) {
        List<Field> fields = new ArrayList<Field>();
        for (Class<?> current = type;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) fields.add(field);
        }
        return fields;
    }

    public static String repairUnescapedQuotes(String json) {
        if (json == null || json.isEmpty()) return json;
        StringBuilder result = new StringBuilder(json.length() + 16);
        boolean inString = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (!inString) {
                result.append(c);
                if (c == '"') inString = true;
            } else if (c == '\\' && i + 1 < json.length()) {
                result.append(c).append(json.charAt(++i));
            } else if (c == '"' && likelyStringTerminator(json, i + 1)) {
                result.append(c);
                inString = false;
            } else if (c == '"') {
                result.append("\\\"");
            } else result.append(c);
        }
        return result.toString();
    }

    private static boolean likelyStringTerminator(String json, int from) {
        int i = from;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        if (i >= json.length()) return true;
        char c = json.charAt(i);
        if (c == '}' || c == ']' || c == ':') return true;
        if (c != ',') return false;
        i++;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        return i >= json.length() || "{[\"-0123456789tfn".indexOf(json.charAt(i)) >= 0;
    }

    public static String extractJsonFromResponse(String response) {
        if (response == null) return null;
        String trimmed = response.trim();
        String block = extractJsonFromCodeBlock(response);
        if (block != null) return block;
        if ((trimmed.startsWith("{") && trimmed.endsWith("}"))
                || (trimmed.startsWith("[") && trimmed.endsWith("]"))) return trimmed;
        String object = balancedCandidate(response, '{', '}');
        if (object != null) return object;
        String array = balancedCandidate(response, '[', ']');
        return array == null ? response : array;
    }

    private static String extractJsonFromCodeBlock(String response) {
        int start = response.indexOf("```");
        while (start >= 0) {
            int contentStart = response.indexOf('\n', start);
            if (contentStart < 0) contentStart = start + 3;
            else contentStart++;
            int end = response.indexOf("```", contentStart);
            if (end < 0) return null;
            String candidate = response.substring(contentStart, end).trim();
            if ((candidate.startsWith("{") && candidate.endsWith("}"))
                    || (candidate.startsWith("[") && candidate.endsWith("]"))) return candidate;
            start = response.indexOf("```", end + 3);
        }
        return null;
    }

    private static String balancedCandidate(String source, char open, char close) {
        int start = source.indexOf(open);
        while (start >= 0) {
            int depth = 0;
            boolean inString = false;
            for (int i = start; i < source.length(); i++) {
                char c = source.charAt(i);
                if (inString) {
                    if (c == '\\') i++;
                    else if (c == '"') inString = false;
                } else if (c == '"') inString = true;
                else if (c == open) depth++;
                else if (c == close && --depth == 0) return source.substring(start, i + 1);
            }
            start = source.indexOf(open, start + 1);
        }
        return null;
    }
}
