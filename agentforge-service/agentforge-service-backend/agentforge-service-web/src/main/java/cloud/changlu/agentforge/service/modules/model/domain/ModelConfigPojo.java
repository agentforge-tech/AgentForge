package cloud.changlu.agentforge.service.modules.model.domain;

import java.util.Date;

/**
 * LLM 模型配置持久化对象，对应表 {@code ai_model_config}。
 *
 * @author changlu
 * @since 2026-10-14
 */
public class ModelConfigPojo {

    private Long id;
    private String name;
    private Integer provider;
    private Integer modelType;
    private String modelname;
    private String url;
    private String apiKey;

    /**
     * 模型参数 JSON 字符串，与 {@link ModelParam} 类结构对齐。
     *
     * <p>形如 {"maxInputKTokens":200,"maxOutputKTokens":8,"supportsImage":true}；
     * 为空表示按框架模型注册表推断。接口层原样透传，由消费端解析。
     */
    private String modelParam;

    private Integer createType;
    private Long createUserId;
    private Integer isDeleted;
    private Date createTime;
    private Date modifyTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getProvider() {
        return provider;
    }

    public void setProvider(Integer provider) {
        this.provider = provider;
    }

    public Integer getModelType() {
        return modelType;
    }

    public void setModelType(Integer modelType) {
        this.modelType = modelType;
    }

    public String getModelname() {
        return modelname;
    }

    public void setModelname(String modelname) {
        this.modelname = modelname;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModelParam() {
        return modelParam;
    }

    public void setModelParam(String modelParam) {
        this.modelParam = modelParam;
    }

    public Integer getCreateType() {
        return createType;
    }

    public void setCreateType(Integer createType) {
        this.createType = createType;
    }

    public Long getCreateUserId() {
        return createUserId;
    }

    public void setCreateUserId(Long createUserId) {
        this.createUserId = createUserId;
    }

    public Integer getIsDeleted() {
        return isDeleted;
    }

    public void setIsDeleted(Integer isDeleted) {
        this.isDeleted = isDeleted;
    }

    public Date getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Date createTime) {
        this.createTime = createTime;
    }

    public Date getModifyTime() {
        return modifyTime;
    }

    public void setModifyTime(Date modifyTime) {
        this.modifyTime = modifyTime;
    }
}
