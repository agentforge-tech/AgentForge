package cloud.changlu.agentforge.service.knowledge.yuque;

import cloud.changlu.agentforge.service.knowledge.yuque.support.YuqueKnowledgeConfig;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** {@link YuqueKnowledgeConfig} 配置校验、序列化与掩码。 */
public class YuqueKnowledgeConfigTest {

    @Test
    public void shouldParseAndSerializeConfig() {
        YuqueKnowledgeConfig config =
                YuqueKnowledgeConfig.of("https://www.yuque.com/team/book", "token123456");
        String json = config.toJson();
        YuqueKnowledgeConfig parsed = YuqueKnowledgeConfig.fromJson(json);
        assertEquals("https://www.yuque.com/team/book", parsed.getUrl());
        assertEquals("token123456", parsed.getToken());
    }

    @Test
    public void shouldRejectInvalidUrlAndToken() {
        expectIllegal("", "t");
        expectIllegal("ftp://a", "t");
        expectIllegal("https://a", "");
        YuqueKnowledgeConfig.of("http://a", "t");
    }

    private void expectIllegal(String url, String token) {
        try {
            YuqueKnowledgeConfig.of(url, token);
            fail("应当抛出非法参数异常");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void shouldMaskTokenForDisplay() {
        YuqueKnowledgeConfig config =
                YuqueKnowledgeConfig.of("https://www.yuque.com/team/book", "abcdefgh12345678");
        String masked = config.toMaskedJson();
        assertTrue(masked.contains("abcd"));
        assertFalse(masked.contains("abcdefgh12345678"));
        assertTrue(
                YuqueKnowledgeConfig.isMaskedToken(
                        YuqueKnowledgeConfig.maskToken("abcdefgh12345678")));
        assertFalse(YuqueKnowledgeConfig.isMaskedToken("abcdefgh12345678"));
        assertNull(YuqueKnowledgeConfig.fromJson(""));
    }
}
