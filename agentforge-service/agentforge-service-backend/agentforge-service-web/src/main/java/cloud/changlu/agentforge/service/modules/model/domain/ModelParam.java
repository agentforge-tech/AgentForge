package cloud.changlu.agentforge.service.modules.model.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 模型自定义参数（{@code model_param} JSON 的类结构）。
 *
 * <p>把「可调的模型参数」收拢到一个对象，避免在 {@code ai_model_config} 表上不断追加散落列：
 *
 * <ul>
 *   <li>所有字段均可空，为空表示「未配置」，运行期回退框架 {@code LlmModelConfigRegistry} 推断；
 *   <li>容量字段以 K（千 token）为单位存储，运行期再换算为实际 token；
 *   <li>未知字段一律忽略（{@code ignoreUnknown}），旧版本读取新数据不报错。
 * </ul>
 *
 * <p>{@code supportsImage} 是三态布尔：{@code null} 表示未声明（回退注册表推断）， {@code true}/{@code false}
 * 表示显式声明，二者语义不同，不得用原始 {@code boolean} 承载。
 *
 * <p>后续新增可调参数（温度、topP、是否支持工具、视频输入等）直接在本类追加字段即可， 表结构、Mapper 与接口结构均无需变更；不同 {@code model_type}
 * 的消费差异由消费侧分派。
 *
 * @author changlu
 * @since 2026-12-23
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ModelParam {

    /** 最大输入上下文，单位 K；为空表示按注册表推断。 */
    private Integer maxInputKTokens;

    /** 最大输出 token，单位 K；为空表示按注册表推断。 */
    private Integer maxOutputKTokens;

    /** 是否支持图片识别；null=未声明（回退注册表/provider 默认），true/false=显式声明。 */
    private Boolean supportsImage;

    public Integer getMaxInputKTokens() {
        return maxInputKTokens;
    }

    public void setMaxInputKTokens(Integer maxInputKTokens) {
        this.maxInputKTokens = maxInputKTokens;
    }

    public Integer getMaxOutputKTokens() {
        return maxOutputKTokens;
    }

    public void setMaxOutputKTokens(Integer maxOutputKTokens) {
        this.maxOutputKTokens = maxOutputKTokens;
    }

    public Boolean getSupportsImage() {
        return supportsImage;
    }

    public void setSupportsImage(Boolean supportsImage) {
        this.supportsImage = supportsImage;
    }

    /** 无任何有效配置时视为空对象，持久化与传输时省略。不参与 JSON 序列化。 */
    @JsonIgnore
    public boolean isEmpty() {
        return maxInputKTokens == null && maxOutputKTokens == null && supportsImage == null;
    }

    /**
     * 归一：非正数容量规整为 null（即「未配置」），避免脏数据写进库。
     *
     * <p>{@code supportsImage} 三态均合法，不做归一。
     */
    public void normalize() {
        if (maxInputKTokens != null && maxInputKTokens <= 0) {
            maxInputKTokens = null;
        }
        if (maxOutputKTokens != null && maxOutputKTokens <= 0) {
            maxOutputKTokens = null;
        }
    }
}
