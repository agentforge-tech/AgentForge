package cloud.changlu.agentforge.service.knowledge.source.yuque.client.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.util.StringUtils;

/**
 * 语雀知识库配置（url + token）。
 *
 * <p>存储形态为 {@code {"url":"...","token":"..."}}，对前端输出时 token 做掩码处理，避免泄露。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class YuqueKnowledgeConfig {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private String url;
    private String token;

    public YuqueKnowledgeConfig() {}

    public YuqueKnowledgeConfig(String url, String token) {
        this.url = url;
        this.token = token;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    /** 校验必填项。 */
    public static YuqueKnowledgeConfig of(String url, String token) {
        if (!StringUtils.hasText(url)) {
            throw new IllegalArgumentException("Yuque knowledge base URL cannot be empty");
        }
        if (!StringUtils.hasText(token)) {
            throw new IllegalArgumentException("Yuque token cannot be empty");
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new IllegalArgumentException(
                    "Yuque knowledge base URL must start with http:// or https://");
        }
        return new YuqueKnowledgeConfig(url.trim(), token.trim());
    }

    public String toJson() {
        try {
            return MAPPER.writeValueAsString(this);
        } catch (Exception e) {
            throw new IllegalStateException("语雀配置序列化失败", e);
        }
    }

    public static YuqueKnowledgeConfig fromJson(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return MAPPER.readValue(json, YuqueKnowledgeConfig.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("语雀配置解析失败", e);
        }
    }

    /** 返回 token 掩码后的配置 JSON（保留前 4 后 4 位）。 */
    public String toMaskedJson() {
        String maskedToken = maskToken(token);
        try {
            YuqueKnowledgeConfig masked = new YuqueKnowledgeConfig(url, maskedToken);
            return MAPPER.writeValueAsString(masked);
        } catch (Exception e) {
            return "{}";
        }
    }

    public static String maskToken(String token) {
        if (token == null || token.isEmpty()) {
            return "";
        }
        if (token.length() <= 8) {
            return repeat("*", token.length());
        }
        return token.substring(0, 4)
                + repeat("*", token.length() - 8)
                + token.substring(token.length() - 4);
    }

    private static String repeat(String value, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.append(value);
        }
        return sb.toString();
    }

    /** 判断传入 token 是否为掩码值（保存时遇到掩码需沿用旧值）。 */
    public static boolean isMaskedToken(String token) {
        return token != null && token.contains("*");
    }
}
