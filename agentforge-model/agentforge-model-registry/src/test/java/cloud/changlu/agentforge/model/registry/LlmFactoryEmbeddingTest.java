package cloud.changlu.agentforge.model.registry;

import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.model.embedding.batching.BatchingEmbeddingModel;
import cloud.changlu.agentforge.model.openai.embedding.OpenAiEmbeddingModel;
import cloud.changlu.agentforge.model.registry.config.LlmBasicConfig;
import cloud.changlu.agentforge.model.registry.constant.LlmConstant;
import cloud.changlu.agentforge.model.registry.enums.LlmEnum;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Embedding 装配层测试：验证 LlmFactory 能按厂商构建 EmbeddingModel。
 *
 * <p>不访问真实模型服务。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class LlmFactoryEmbeddingTest {

    @Test
    public void shouldBuildOpenAiEmbeddingModel() {
        LlmBasicConfig config =
                LlmBasicConfig.builder()
                        .provider(LlmEnum.OPENAI.getCode())
                        .url("http://localhost:9997/v1")
                        .modelName("conan-embedding-v1")
                        .build();

        EmbeddingModel model = LlmFactory.buildEmbeddingModel(config);
        assertTrue(model instanceof OpenAiEmbeddingModel);
    }

    @Test
    public void shouldWrapOpenAiEmbeddingWithBatchingWhenConfigured() {
        LlmBasicConfig config =
                LlmBasicConfig.builder()
                        .provider(LlmEnum.OPENAI.getCode())
                        .url("http://localhost:9997/v1")
                        .modelName("conan-embedding-v1")
                        .prop(LlmConstant.EMBEDDING_BATCH_SIZE, "5")
                        .build();

        EmbeddingModel model = LlmFactory.buildEmbeddingModel(config);
        assertTrue(model instanceof BatchingEmbeddingModel);
        assertEquals(5, ((BatchingEmbeddingModel) model).getBatchSize());
    }

    @Test
    public void shouldBuildXinferenceEmbeddingModel() {
        LlmBasicConfig config =
                LlmBasicConfig.builder()
                        .provider(LlmEnum.XINFERENCE.getCode())
                        .url("http://172.16.10.163:9997")
                        .modelName("conan-embedding-v1")
                        .build();

        EmbeddingModel model = LlmFactory.buildEmbeddingModel(config);
        assertTrue(model instanceof BatchingEmbeddingModel);
    }

    @Test
    public void shouldBuildDashScopeEmbeddingModel() {
        LlmBasicConfig config =
                LlmBasicConfig.builder()
                        .provider(LlmEnum.DASHSCOPE.getCode())
                        .modelName("text-embedding-v3")
                        .build();

        assertTrue(LlmFactory.buildEmbeddingModel(config) instanceof OpenAiEmbeddingModel);
    }

    @Test
    public void shouldRejectEmbeddingForAnthropic() {
        LlmBasicConfig config =
                LlmBasicConfig.builder()
                        .provider(LlmEnum.ANTHROPIC.getCode())
                        .url("https://api.anthropic.com")
                        .modelName("claude-3-haiku")
                        .build();

        assertThrows(
                UnsupportedOperationException.class, () -> LlmFactory.buildEmbeddingModel(config));
    }

    @Test
    public void shouldNormalizeXinferenceRootUrlToV1() {
        // 反射调用包内静态方法验证 URL 归一逻辑
        try {
            java.lang.reflect.Method method =
                    cloud.changlu.agentforge.model.registry.models.XinferenceModel.class
                            .getDeclaredMethod("normalizeEmbeddingBaseUrl", String.class);
            method.setAccessible(true);
            assertEquals(
                    "http://172.16.10.163:9997/v1",
                    method.invoke(null, "http://172.16.10.163:9997"));
            assertEquals(
                    "http://172.16.10.163:9997/v1",
                    method.invoke(null, "http://172.16.10.163:9997/"));
            assertEquals(
                    "http://172.16.10.163:9997/v1",
                    method.invoke(null, "http://172.16.10.163:9997/v1"));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
