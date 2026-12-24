package cloud.changlu.agentforge.service.modules.model.domain.req;

/**
 * 模型能力查询请求：按表单当前填写的连接信息推断注册表默认能力。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class ModelCapabilityLookupReq {

    private String url;
    private String modelname;
    private Integer provider;

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getModelname() {
        return modelname;
    }

    public void setModelname(String modelname) {
        this.modelname = modelname;
    }

    public Integer getProvider() {
        return provider;
    }

    public void setProvider(Integer provider) {
        this.provider = provider;
    }
}
