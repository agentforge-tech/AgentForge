package cloud.changlu.agentforge.service.modules.model.domain.transfer;

import cloud.changlu.agentforge.model.registry.config.LlmBasicConfig;
import cloud.changlu.agentforge.model.registry.constant.LlmConstant;
import cloud.changlu.agentforge.service.modules.model.domain.ModelConfigPojo;
import cloud.changlu.agentforge.service.modules.model.domain.ModelParam;
import cloud.changlu.agentforge.service.modules.model.domain.ModelParamSupport;
import cloud.changlu.agentforge.service.modules.model.domain.req.ModelConfigUpsertReq;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelConfigDetailVo;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelConfigVo;
import cloud.changlu.agentforge.service.modules.model.enums.LlmModelTypeEnum;
import cloud.changlu.agentforge.service.modules.model.enums.LlmProviderEnum;

/**
 * LLM 模型配置对象转换工具。
 *
 * @author changlu
 * @since 2026-10-14
 */
public final class ModelConfigTransfer {

    private ModelConfigTransfer() {}

    public static ModelConfigPojo toPojo(ModelConfigUpsertReq req) {
        ModelConfigPojo pojo = new ModelConfigPojo();
        pojo.setId(req.getId());
        pojo.setName(req.getName());
        pojo.setProvider(req.getProvider());
        pojo.setModelType(req.getModelType());
        pojo.setModelname(req.getModelname());
        pojo.setUrl(req.getUrl());
        pojo.setApiKey(req.getApiKey());
        pojo.setModelParam(req.getModelParam());
        pojo.setCreateType(req.getCreateType());
        pojo.setCreateUserId(req.getCreateUserId());
        return pojo;
    }

    public static ModelConfigVo toVo(ModelConfigPojo pojo) {
        if (pojo == null) {
            return null;
        }
        ModelConfigVo vo = new ModelConfigVo();
        vo.setId(pojo.getId());
        vo.setName(pojo.getName());
        vo.setProvider(pojo.getProvider());
        vo.setProviderName(providerName(pojo.getProvider()));
        vo.setModelType(pojo.getModelType());
        vo.setModelTypeName(modelTypeName(pojo.getModelType()));
        vo.setModelname(pojo.getModelname());
        vo.setUrl(pojo.getUrl());
        vo.setHasApiKey(pojo.getApiKey() != null && !pojo.getApiKey().trim().isEmpty());
        vo.setModelParam(pojo.getModelParam());
        vo.setCreateType(pojo.getCreateType());
        vo.setCreateUserId(pojo.getCreateUserId());
        vo.setCreateTime(pojo.getCreateTime());
        vo.setModifyTime(pojo.getModifyTime());
        return vo;
    }

    public static ModelConfigDetailVo toDetailVo(ModelConfigPojo pojo) {
        if (pojo == null) {
            return null;
        }
        ModelConfigVo base = toVo(pojo);
        ModelConfigDetailVo detail = new ModelConfigDetailVo();
        detail.setId(base.getId());
        detail.setName(base.getName());
        detail.setProvider(base.getProvider());
        detail.setProviderName(base.getProviderName());
        detail.setModelType(base.getModelType());
        detail.setModelTypeName(base.getModelTypeName());
        detail.setModelname(base.getModelname());
        detail.setUrl(base.getUrl());
        detail.setHasApiKey(base.getHasApiKey());
        detail.setModelParam(base.getModelParam());
        detail.setCreateType(base.getCreateType());
        detail.setCreateUserId(base.getCreateUserId());
        detail.setCreateTime(base.getCreateTime());
        detail.setModifyTime(base.getModifyTime());
        detail.setApiKey(pojo.getApiKey());
        return detail;
    }

    public static LlmBasicConfig toBasicConfig(ModelConfigPojo pojo) {
        LlmBasicConfig.Builder builder =
                LlmBasicConfig.builder()
                        .provider(pojo.getProvider())
                        .url(pojo.getUrl())
                        .modelName(pojo.getModelname())
                        .apiKey(pojo.getApiKey());
        applyChatModelParam(builder, pojo);
        return builder.build();
    }

    /**
     * chat 类别消费 model_param：显式配置的输出上限通过框架 props 通道（{@code maxTokens}）
     * 注入运行期；输入上限与模态能力不参与请求构建，由上层做上下文预算与附件预检。
     *
     * <p>后续其他 model_type 需要差异化消费时，在此按类别分派即可（字段全集共享，消费子集按类别裁剪）。
     */
    private static void applyChatModelParam(LlmBasicConfig.Builder builder, ModelConfigPojo pojo) {
        if (pojo.getModelType() != null && pojo.getModelType() != LlmModelTypeEnum.CHAT.getCode()) {
            return;
        }
        ModelParam param = ModelParamSupport.parse(pojo.getModelParam());
        if (param == null || param.getMaxOutputKTokens() == null) {
            return;
        }
        // K 换算为实际 token，上限截断保护 int
        long actual = param.getMaxOutputKTokens().longValue() * 1000L;
        if (actual > Integer.MAX_VALUE) {
            actual = Integer.MAX_VALUE;
        }
        builder.prop(LlmConstant.MAX_TOKENS, String.valueOf((int) actual));
    }

    private static String providerName(Integer provider) {
        LlmProviderEnum providerEnum = LlmProviderEnum.of(provider);
        return providerEnum == null ? null : providerEnum.getDesc();
    }

    private static String modelTypeName(Integer modelType) {
        LlmModelTypeEnum modelTypeEnum = LlmModelTypeEnum.of(modelType);
        return modelTypeEnum == null ? null : modelTypeEnum.getDesc();
    }
}
