package cloud.changlu.agentforge.service.modules.model.domain.vo;

/** 模型下拉选项中供页面使用的轻量能力配置。 */
public class ModelCapabilityOptionVo {
    private Integer maxInputKTokens;
    private Integer maxOutputKTokens;

    /**
     * 是否支持图片识别。
     *
     * <p>来源优先级：模型配置页显式声明的 {@code model_param.supportsImage} > 框架注册表映射 > 协议兜底。null 表示未声明，由消费端自行回退。
     */
    private Boolean supportsImage;

    public ModelCapabilityOptionVo() {}

    public ModelCapabilityOptionVo(Integer maxInputKTokens, Integer maxOutputKTokens) {
        this.maxInputKTokens = maxInputKTokens;
        this.maxOutputKTokens = maxOutputKTokens;
    }

    public ModelCapabilityOptionVo(
            Integer maxInputKTokens, Integer maxOutputKTokens, Boolean supportsImage) {
        this.maxInputKTokens = maxInputKTokens;
        this.maxOutputKTokens = maxOutputKTokens;
        this.supportsImage = supportsImage;
    }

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
}
