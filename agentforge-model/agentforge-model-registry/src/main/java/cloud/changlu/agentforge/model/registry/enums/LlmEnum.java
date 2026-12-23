package cloud.changlu.agentforge.model.registry.enums;

import cloud.changlu.agentforge.model.registry.models.AnthropicModel;
import cloud.changlu.agentforge.model.registry.models.DashScopeModel;
import cloud.changlu.agentforge.model.registry.models.DeepSeekModel;
import cloud.changlu.agentforge.model.registry.models.IModel;
import cloud.changlu.agentforge.model.registry.models.OpenAiModel;
import cloud.changlu.agentforge.model.registry.models.XinferenceModel;

/**
 * 大模型厂商枚举
 *
 * @author changlu
 * @since 2026-09-16
 */
public enum LlmEnum {

    // OpenAI Chat Completions 协议，同时兼容 OpenAI-compatible 服务（DashScope / Ollama / Xinference 等，配置对应
    // url 即可）
    OPENAI(1, "OpenAI", OpenAiModel.class),
    ANTHROPIC(2, "Anthropic", AnthropicModel.class),
    // DeepSeek：Chat 走 OpenAI 兼容协议，FIM 走 Beta 的 /completions（自动补齐 /beta）
    DEEPSEEK(3, "DeepSeek", DeepSeekModel.class),
    // 阿里云百炼：Chat 走 OpenAI 兼容协议，FIM 走 Partial Mode（仅前缀续写）
    DASHSCOPE(4, "DashScope", DashScopeModel.class),
    // Xinference：Chat 走 OpenAI 兼容协议，额外支持 reasoning_effort 与 chat_template_kwargs 思考开关
    XINFERENCE(5, "Xinference", XinferenceModel.class);

    private final int code;
    private final String desc;
    private final Class<? extends IModel> modelClazz;

    LlmEnum(int code, String desc, Class<? extends IModel> modelClazz) {
        this.code = code;
        this.desc = desc;
        this.modelClazz = modelClazz;
    }

    public int getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    public Class<? extends IModel> getModelClazz() {
        return modelClazz;
    }

    /** 根据 code 获取枚举 */
    public static LlmEnum of(Integer code) {
        for (LlmEnum e : values()) {
            if (code != null && e.code == code) {
                return e;
            }
        }
        return null;
    }
}
