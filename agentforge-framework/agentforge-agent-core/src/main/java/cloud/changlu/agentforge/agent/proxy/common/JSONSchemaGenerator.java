package cloud.changlu.agentforge.agent.proxy.common;

import cloud.changlu.agentforge.agent.proxy.common.annotation.AiFieldDescription;
import cloud.changlu.agentforge.model.internal.json.Json;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds a small, dependency-free response contract for proxy prompts. */
public final class JSONSchemaGenerator {

    private JSONSchemaGenerator() {}

    public static String generateSchemaDescription(Type type) {
        if (type == null
                || type == String.class
                || type == void.class
                || type == Void.class
                || isScalar(type)) return "";
        StringBuilder result = new StringBuilder("请严格按照以下JSON格式返回数据：\n");
        if (type instanceof ParameterizedType) {
            Type raw = ((ParameterizedType) type).getRawType();
            if (raw instanceof Class && List.class.isAssignableFrom((Class<?>) raw))
                result.append("返回一个JSON数组。\n");
            else if (raw instanceof Class && Map.class.isAssignableFrom((Class<?>) raw))
                result.append("返回一个JSON对象。\n");
        } else if (type instanceof Class && ((Class<?>) type).isArray()) {
            result.append("返回一个JSON数组。\n");
        }
        result.append("字段说明：\n");
        if (type instanceof Class)
            appendFields(result, (Class<?>) type, "", new ArrayList<Class<?>>());
        else result.append("返回值类型：").append(type.getTypeName()).append("\n");
        result.append("\n示例格式：\n").append(Json.stringify(example(type, new ArrayList<Class<?>>())));
        return result.toString();
    }

    public static String generateSchemaDescription(Class<?> type) {
        return generateSchemaDescription((Type) type);
    }

    private static boolean isScalar(Type type) {
        if (!(type instanceof Class)) return false;
        Class<?> clazz = (Class<?>) type;
        return clazz.isPrimitive()
                || Number.class.isAssignableFrom(clazz)
                || clazz == Boolean.class
                || clazz == Character.class
                || clazz.isEnum();
    }

    private static void appendFields(
            StringBuilder out, Class<?> type, String prefix, List<Class<?>> visiting) {
        if (visiting.contains(type)) return;
        visiting.add(type);
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) continue;
            AiFieldDescription description = field.getAnnotation(AiFieldDescription.class);
            String text = description == null ? "无" : description.value();
            out.append("- ")
                    .append(prefix)
                    .append(field.getName())
                    .append(" (")
                    .append(label(field.getType()))
                    .append("): ")
                    .append(text);
            if (description != null && !description.example().isEmpty())
                out.append("，示例：").append(description.example());
            if (description != null && !description.required()) out.append("，可选");
            out.append("\n");
            if (isCustom(field.getType()))
                appendFields(out, field.getType(), prefix + "  ", visiting);
        }
        visiting.remove(type);
    }

    private static boolean isCustom(Class<?> type) {
        return !type.isPrimitive()
                && type != String.class
                && !Number.class.isAssignableFrom(type)
                && type != Boolean.class
                && type != Character.class
                && !type.isEnum()
                && !List.class.isAssignableFrom(type)
                && !Map.class.isAssignableFrom(type)
                && !type.isArray();
    }

    private static String label(Class<?> type) {
        if (type == String.class) return "字符串";
        if (type == int.class || type == Integer.class || type == long.class || type == Long.class)
            return "整数";
        if (type == float.class
                || type == Float.class
                || type == double.class
                || type == Double.class) return "数字";
        if (type == boolean.class || type == Boolean.class) return "布尔值";
        if (type.isEnum()) return "枚举";
        if (List.class.isAssignableFrom(type) || type.isArray()) return "数组";
        if (Map.class.isAssignableFrom(type)) return "对象";
        return type.getSimpleName();
    }

    private static Object example(Type type, List<Class<?>> visiting) {
        if (type instanceof ParameterizedType) {
            ParameterizedType parameterized = (ParameterizedType) type;
            Type raw = parameterized.getRawType();
            Type[] args = parameterized.getActualTypeArguments();
            if (raw instanceof Class && List.class.isAssignableFrom((Class<?>) raw)) {
                List<Object> values = new ArrayList<Object>();
                values.add(example(args.length == 0 ? String.class : args[0], visiting));
                return values;
            }
            if (raw instanceof Class && Map.class.isAssignableFrom((Class<?>) raw))
                return new LinkedHashMap<String, Object>();
            return example(raw, visiting);
        }
        if (!(type instanceof Class)) return "示例内容";
        Class<?> clazz = (Class<?>) type;
        if (clazz == String.class) return "示例内容";
        if (clazz == int.class
                || clazz == Integer.class
                || clazz == long.class
                || clazz == Long.class) return 123;
        if (clazz == double.class
                || clazz == Double.class
                || clazz == float.class
                || clazz == Float.class) return 12.34;
        if (clazz == boolean.class || clazz == Boolean.class) return true;
        if (clazz.isEnum()) return ((Enum<?>) clazz.getEnumConstants()[0]).name();
        if (clazz.isArray())
            return java.util.Collections.singletonList(example(clazz.getComponentType(), visiting));
        if (List.class.isAssignableFrom(clazz)) return java.util.Collections.singletonList("示例项");
        if (Map.class.isAssignableFrom(clazz)) return new LinkedHashMap<String, Object>();
        if (visiting.contains(clazz)) return new LinkedHashMap<String, Object>();
        visiting.add(clazz);
        Map<String, Object> object = new LinkedHashMap<String, Object>();
        for (Field field : clazz.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) continue;
            AiFieldDescription description = field.getAnnotation(AiFieldDescription.class);
            if (description != null && !description.example().isEmpty())
                object.put(field.getName(), description.example());
            else object.put(field.getName(), example(field.getGenericType(), visiting));
        }
        visiting.remove(clazz);
        return object;
    }
}
