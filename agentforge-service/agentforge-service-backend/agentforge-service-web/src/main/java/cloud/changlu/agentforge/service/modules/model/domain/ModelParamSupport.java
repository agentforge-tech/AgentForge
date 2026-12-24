package cloud.changlu.agentforge.service.modules.model.domain;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * {@code model_param} JSON 解析工具（消费侧统一入口）。
 *
 * <p>服务端落库前与运行期消费前都经此处解析：空串、空白、非法 JSON 一律降级为 {@code null}（即「未配置」，回退注册表推断），保证历史脏数据不阻断模型调用。
 *
 * <p>校验失败需要抛错的场景（入口防脏数据）走 {@link #normalize(String)}； 容错消费场景走 {@link #parse(String)}。
 *
 * @author changlu
 * @since 2026-12-23
 */
public final class ModelParamSupport {

    /** 共享 Jackson 实例：无业务状态，线程安全。 */
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private ModelParamSupport() {}

    /**
     * 容错解析：为空 / 非法 JSON 返回 {@code null}，不抛异常。
     *
     * <p>适用读取链路与运行期消费（模型配置解析失败只降级能力参数，不影响模型可用性）。
     */
    public static ModelParam parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            ModelParam param = JSON_MAPPER.readValue(raw.trim(), ModelParam.class);
            if (param == null) {
                return null;
            }
            param.normalize();
            return param.isEmpty() ? null : param;
        } catch (Exception e) {
            // 历史脏数据降级为「未配置」
            return null;
        }
    }

    /**
     * 入口归一：校验必须是合法 JSON 对象，字段级归一后重新序列化为规范形态。
     *
     * <ul>
     *   <li>空串/空白 → {@code null}；
     *   <li>非 JSON 对象（数组/标量/非法串）→ {@link IllegalArgumentException}；
     *   <li>归一后为空对象 → {@code null}（不落空 JSON）。
     * </ul>
     *
     * <p>返回的字符串一定是「归一后的规范 JSON」，脏值（0/负数容量）在入口被洗掉。
     */
    public static String normalize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            if (!JSON_MAPPER.readTree(trimmed).isObject()) {
                throw new IllegalArgumentException("模型参数必须是 JSON 对象");
            }
            ModelParam param = JSON_MAPPER.readValue(trimmed, ModelParam.class);
            if (param == null) {
                return null;
            }
            param.normalize();
            return param.isEmpty() ? null : JSON_MAPPER.writeValueAsString(param);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("模型参数不是合法的 JSON 对象");
        }
    }
}
