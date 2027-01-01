package cloud.changlu.agentforge.agent.component.tool.local.support;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 将本地工具返回的 Java Bean 转成轻量 JSON 编码器支持的树，不改变其他 JSON 调用方。 */
public final class LocalToolResultConverter {

    private LocalToolResultConverter() {}

    public static Object convert(Object value) {
        return convert(value, new IdentityHashMap<Object, Boolean>());
    }

    private static Object convert(Object value, IdentityHashMap<Object, Boolean> path) {
        if (value == null
                || value instanceof CharSequence
                || value instanceof Character
                || value instanceof Number
                || value instanceof Boolean
                || value instanceof Enum) {
            return value;
        }
        // 仅检测当前递归路径，兄弟节点引用同一个对象时仍应各自输出。
        if (path.put(value, Boolean.TRUE) != null) {
            return null;
        }
        try {
            if (value instanceof Map) {
                Map<String, Object> result = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                    result.put(String.valueOf(entry.getKey()), convert(entry.getValue(), path));
                }
                return result;
            }
            if (value instanceof Iterable) {
                List<Object> result = new ArrayList<>();
                for (Object item : (Iterable<?>) value) {
                    result.add(convert(item, path));
                }
                return result;
            }
            Class<?> type = value.getClass();
            if (type.isArray()) {
                int length = Array.getLength(value);
                List<Object> result = new ArrayList<>(length);
                for (int i = 0; i < length; i++) {
                    result.add(convert(Array.get(value, i), path));
                }
                return result;
            }
            // UUID、日期等 JDK 值对象保留原有文本表示，不展开其内部属性。
            if (type.getName().startsWith("java.")) {
                return value;
            }
            Map<String, Object> properties = new LinkedHashMap<>();
            for (PropertyDescriptor property :
                    Introspector.getBeanInfo(type, Object.class).getPropertyDescriptors()) {
                Method getter = property.getReadMethod();
                if (getter != null && !Boolean.TRUE.equals(property.getValue("transient"))) {
                    properties.put(property.getName(), convert(getter.invoke(value), path));
                }
            }
            for (Field field : type.getFields()) {
                int modifiers = field.getModifiers();
                if (!Modifier.isStatic(modifiers)
                        && !Modifier.isTransient(modifiers)
                        && !field.isSynthetic()
                        && !properties.containsKey(field.getName())) {
                    properties.put(field.getName(), convert(field.get(value), path));
                }
            }
            return properties.isEmpty() ? value : properties;
        } catch (IntrospectionException | ReflectiveOperationException e) {
            throw new IllegalStateException("无法序列化工具返回值: " + value.getClass().getName(), e);
        } finally {
            path.remove(value);
        }
    }
}
