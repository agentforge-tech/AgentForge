package cloud.changlu.agentforge.service.modules.model.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** {@link ModelParam} 的序列化契约与归一行为：保证前端「保存后再打开能回填」。 */
public class ModelParamTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    public void survivesJsonRoundTrip() throws Exception {
        ModelParam param = new ModelParam();
        param.setMaxInputKTokens(200);
        param.setMaxOutputKTokens(8);
        param.setSupportsImage(Boolean.TRUE);

        String json = mapper.writeValueAsString(param);
        ModelParam back = mapper.readValue(json, ModelParam.class);

        assertEquals(Integer.valueOf(200), back.getMaxInputKTokens());
        assertEquals(Integer.valueOf(8), back.getMaxOutputKTokens());
        assertEquals(Boolean.TRUE, back.getSupportsImage());
    }

    @Test
    public void doesNotSerializeHelperMethod() throws Exception {
        ModelParam param = new ModelParam();
        param.setMaxInputKTokens(128);

        String json = mapper.writeValueAsString(param);

        assertTrue(json.contains("maxInputKTokens"));
        // isEmpty 是判断方法，不能因为 getter 命名规则被当成属性写进配置。
        assertFalse(json.contains("empty"));
    }

    @Test
    public void normalizeDropsNonPositiveValues() {
        ModelParam param = new ModelParam();
        param.setMaxInputKTokens(0);
        param.setMaxOutputKTokens(-1);

        param.normalize();

        assertNull(param.getMaxInputKTokens());
        assertNull(param.getMaxOutputKTokens());
        assertTrue(param.isEmpty());
    }

    @Test
    public void normalizeKeepsThreeStateBoolean() {
        // supportsImage 三态均合法：null=未声明回退，false=显式仅文本，归一不得改变它。
        ModelParam param = new ModelParam();
        param.setSupportsImage(Boolean.FALSE);
        param.setMaxInputKTokens(-5);

        param.normalize();

        assertNull(param.getMaxInputKTokens());
        assertEquals(Boolean.FALSE, param.getSupportsImage());
        assertFalse(param.isEmpty());
    }

    @Test
    public void unknownFieldsAreIgnored() throws Exception {
        // 前端或旧版本可能多传字段，解析不应失败。
        ModelParam back =
                mapper.readValue("{\"maxInputKTokens\":64,\"futureParam\":1}", ModelParam.class);

        assertEquals(Integer.valueOf(64), back.getMaxInputKTokens());
    }

    @Test
    public void supportsImageThreeStateFromJson() throws Exception {
        // 缺省键 → null（未声明）；显式 false → false（仅文本）。二者语义不同，必须区分。
        assertNull(
                mapper.readValue("{\"maxInputKTokens\":1}", ModelParam.class).getSupportsImage());
        assertEquals(
                Boolean.FALSE,
                mapper.readValue("{\"supportsImage\":false}", ModelParam.class).getSupportsImage());
    }
}
