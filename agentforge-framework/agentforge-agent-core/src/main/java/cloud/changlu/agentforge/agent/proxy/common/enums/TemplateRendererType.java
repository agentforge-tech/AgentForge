package cloud.changlu.agentforge.agent.proxy.common.enums;

/**
 * @description 渲染器类型配置
 * @author changlu
 * @date 2026/1/27 12:12
 */
public enum TemplateRendererType {
    /** 使用 LangChain4j 的 PromptTemplate */
    DEFAULT(0),

    /** 使用 Handlebars 模板引擎（默认） */
    HANDLEBARS(1),

    /** 使用 FreeMarker 模板引擎 */
    FREEMARKER(2);

    private final int code;

    TemplateRendererType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static TemplateRendererType fromCode(int code) {
        for (TemplateRendererType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return HANDLEBARS; // 默认返回 Handlebars
    }
}
