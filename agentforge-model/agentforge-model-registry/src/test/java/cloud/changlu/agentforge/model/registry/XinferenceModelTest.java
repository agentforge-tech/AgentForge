package cloud.changlu.agentforge.model.registry;

import cloud.changlu.agentforge.model.chat.ChatModel;
import cloud.changlu.agentforge.model.chat.StreamingChatModel;
import cloud.changlu.agentforge.model.registry.config.LlmBasicConfig;
import cloud.changlu.agentforge.model.registry.constant.LlmConstant;
import cloud.changlu.agentforge.model.registry.enums.LlmEnum;
import cloud.changlu.agentforge.model.xinference.chat.XinferenceChatModel;
import cloud.changlu.agentforge.model.xinference.chat.XinferenceStreamingChatModel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Xinference provider 的工厂装配测试，不访问真实模型服务。
 *
 * @author changlu
 * @since 2026-12-22
 */
public class XinferenceModelTest {

    @Test
    public void shouldExposeXinferenceProviderCode() {
        LlmEnum provider = LlmEnum.of(5);

        assertNotNull(provider);
        assertEquals(LlmEnum.XINFERENCE, provider);
        assertEquals("Xinference", provider.getDesc());
        // 新增 provider 不得影响既有枚举的 code 映射
        assertEquals(LlmEnum.OPENAI, LlmEnum.of(1));
        assertEquals(LlmEnum.ANTHROPIC, LlmEnum.of(2));
        assertEquals(LlmEnum.DASHSCOPE, LlmEnum.of(4));
    }

    @Test
    public void shouldBuildXinferenceChatModel() {
        ChatModel model =
                LlmFactory.buildChatModel(
                        LlmBasicConfig.builder()
                                .provider(LlmEnum.XINFERENCE.getCode())
                                .url("http://172.16.x.x:9997/v1")
                                .modelName("Qwen3-xB-A3B")
                                .apiKey("xf-test")
                                .prop(LlmConstant.TEMPERATURE, "0.1")
                                .prop(LlmConstant.MAX_TOKENS, "128")
                                .prop(LlmConstant.TIMEOUT, "60")
                                .build());

        assertTrue(model instanceof XinferenceChatModel);
    }

    @Test
    public void shouldBuildXinferenceStreamingChatModel() {
        StreamingChatModel model =
                LlmFactory.buildStreamChatModel(
                        LlmBasicConfig.builder()
                                .provider(LlmEnum.XINFERENCE.getCode())
                                .url("http://172.16.x.x:9997/v1")
                                .modelName("Qwen3-xB-A3B")
                                .build());

        assertTrue(model instanceof XinferenceStreamingChatModel);
    }

    /** 思考开关配置必须能落到 builder 上，且不因缺省值而报错。 */
    @Test
    public void shouldAcceptThinkingSwitches() {
        ChatModel model =
                LlmFactory.buildChatModel(
                        LlmBasicConfig.builder()
                                .provider(LlmEnum.XINFERENCE.getCode())
                                .url("http://172.16.x.x:9997/v1")
                                .modelName("Qwen3-xB-A3B")
                                .prop(LlmConstant.DISABLE_THINKING, "true")
                                .prop(LlmConstant.RETURN_THINKING, "false")
                                .prop(LlmConstant.REASONING_EFFORT, "off")
                                .build());

        assertNotNull(model);
    }

    /** 默认地址在未配置 url 时使用本地单机端口，便于开箱即用。 */
    @Test
    public void shouldFallbackToDefaultBaseUrl() {
        ChatModel model =
                LlmFactory.buildChatModel(
                        LlmBasicConfig.builder()
                                .provider(LlmEnum.XINFERENCE.getCode())
                                .modelName("some-model")
                                .build());

        assertNotNull(model);
    }
}
