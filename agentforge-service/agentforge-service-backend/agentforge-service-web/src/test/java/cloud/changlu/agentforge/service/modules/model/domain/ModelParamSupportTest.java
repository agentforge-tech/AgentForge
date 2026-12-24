package cloud.changlu.agentforge.service.modules.model.domain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** {@link ModelParamSupport} 的入口归一与容错解析行为。 */
public class ModelParamSupportTest {

    @Test
    public void normalizeReturnsNullForBlank() {
        assertNull(ModelParamSupport.normalize(null));
        assertNull(ModelParamSupport.normalize(""));
        assertNull(ModelParamSupport.normalize("   "));
    }

    @Test
    public void normalizeDropsEmptyObject() {
        // 空对象不落库（NULL 列），交给消费端按注册表推断。
        assertNull(ModelParamSupport.normalize("{}"));
    }

    @Test
    public void normalizeWashesDirtyValues() {
        // 非正数容量视为未配置（序列化为 null）；supportsImage 保留三态语义。
        String normalized =
                ModelParamSupport.normalize(
                        "{\"maxInputKTokens\":0,\"maxOutputKTokens\":-3,\"supportsImage\":false}");

        assertEquals(
                "{\"maxInputKTokens\":null,\"maxOutputKTokens\":null,\"supportsImage\":false}",
                normalized);
    }

    @Test
    public void normalizeRewritesCanonicalJson() throws Exception {
        // 入口统一重序列化：落库数据一定是归一后的规范形态（键顺序由 Jackson 决定）。
        String normalized =
                ModelParamSupport.normalize("{\"maxInputKTokens\":200,\"futureParam\":1}");

        ModelParam parsed =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readValue(normalized, ModelParam.class);
        assertEquals(Integer.valueOf(200), parsed.getMaxInputKTokens());
        assertNull(parsed.getSupportsImage());
    }

    @Test
    public void normalizeRejectsNonObject() {
        for (String bad : new String[] {"[1,2]", "\"str\"", "123", "not-json"}) {
            try {
                ModelParamSupport.normalize(bad);
                fail("应当拒绝非法 JSON: " + bad);
            } catch (IllegalArgumentException e) {
                assertTrue(e.getMessage().contains("JSON"));
            }
        }
    }

    @Test
    public void parseDegradesIllegalJsonToNull() {
        // 容错入口：历史脏数据降级为「未配置」，不抛异常、不阻断模型调用。
        assertNull(ModelParamSupport.parse("not-json"));
        assertNull(ModelParamSupport.parse("[1,2]"));
        assertNull(ModelParamSupport.parse("{}"));
        assertNull(ModelParamSupport.parse("{\"maxInputKTokens\":0}"));
    }

    @Test
    public void parseKeepsValidParam() {
        ModelParam param =
                ModelParamSupport.parse(
                        "{\"maxInputKTokens\":362,\"maxOutputKTokens\":16,"
                                + "\"supportsImage\":true}");

        assertEquals(Integer.valueOf(362), param.getMaxInputKTokens());
        assertEquals(Integer.valueOf(16), param.getMaxOutputKTokens());
        assertEquals(Boolean.TRUE, param.getSupportsImage());
    }
}
