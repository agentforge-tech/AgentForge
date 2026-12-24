package cloud.changlu.agentforge.service.modules.model.domain.vo;

/**
 * 模型能力查询结果：按 baseUrl + modelName 从框架注册表推断的默认能力。
 *
 * <p>用于表单「匹配系统默认」：一键把注册表映射值（容量、模态）回填到高级参数。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class ModelCapabilityLookupVo {

    /** 是否在注册表中命中（精确 url+模型名 或 模型名）。 */
    private Boolean matched;

    /** 匹配方式：exact=精确（url+模型名），name=仅模型名，default=未命中走兜底。 */
    private String matchType;

    private Integer maxInputKTokens;
    private Integer maxOutputKTokens;

    /** 是否支持图片识别（注册表未命中时按 provider 兜底推断）。 */
    private Boolean supportsImage;

    public ModelCapabilityLookupVo() {}

    public ModelCapabilityLookupVo(
            Boolean matched,
            String matchType,
            Integer maxInputKTokens,
            Integer maxOutputKTokens,
            Boolean supportsImage) {
        this.matched = matched;
        this.matchType = matchType;
        this.maxInputKTokens = maxInputKTokens;
        this.maxOutputKTokens = maxOutputKTokens;
        this.supportsImage = supportsImage;
    }

    public Boolean getMatched() {
        return matched;
    }

    public void setMatched(Boolean matched) {
        this.matched = matched;
    }

    public String getMatchType() {
        return matchType;
    }

    public void setMatchType(String matchType) {
        this.matchType = matchType;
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
