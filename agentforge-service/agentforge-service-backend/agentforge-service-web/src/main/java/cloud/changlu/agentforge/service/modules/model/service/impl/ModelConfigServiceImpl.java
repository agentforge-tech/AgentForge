package cloud.changlu.agentforge.service.modules.model.service.impl;

import cloud.changlu.agentforge.agent.config.LlmModelConfig;
import cloud.changlu.agentforge.agent.config.LlmModelConfigRegistry;
import cloud.changlu.agentforge.agent.config.LlmModelConfigRegistryApi;
import cloud.changlu.agentforge.model.chat.ChatModel;
import cloud.changlu.agentforge.model.chat.message.UserMessage;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.request.DefaultChatRequestParameters;
import cloud.changlu.agentforge.model.chat.request.ToolChoice;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.model.registry.LlmFactory;
import cloud.changlu.agentforge.model.tool.spec.ToolParameters;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;
import cloud.changlu.agentforge.service.common.pager.PageResult;
import cloud.changlu.agentforge.service.modules.model.dao.ModelConfigMapper;
import cloud.changlu.agentforge.service.modules.model.domain.ModelConfigPojo;
import cloud.changlu.agentforge.service.modules.model.domain.ModelParam;
import cloud.changlu.agentforge.service.modules.model.domain.ModelParamSupport;
import cloud.changlu.agentforge.service.modules.model.domain.req.ModelCapabilityLookupReq;
import cloud.changlu.agentforge.service.modules.model.domain.req.ModelConfigQueryReq;
import cloud.changlu.agentforge.service.modules.model.domain.req.ModelConfigTestReq;
import cloud.changlu.agentforge.service.modules.model.domain.req.ModelConfigUpsertReq;
import cloud.changlu.agentforge.service.modules.model.domain.transfer.ModelConfigTransfer;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelCapabilityLookupVo;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelCapabilityOptionVo;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelConfigDetailVo;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelConfigOptionVo;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelConfigOptionsVo;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelConfigTestVo;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelConfigVo;
import cloud.changlu.agentforge.service.modules.model.domain.vo.ModelSelectionOptionVo;
import cloud.changlu.agentforge.service.modules.model.enums.LlmModelTypeEnum;
import cloud.changlu.agentforge.service.modules.model.enums.LlmProviderEnum;
import cloud.changlu.agentforge.service.modules.model.service.IModelConfigService;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * LLM 模型配置 Service 实现。
 *
 * @author changlu
 * @since 2026-10-14
 */
@Service
public class ModelConfigServiceImpl implements IModelConfigService {

    private static final LlmModelConfigRegistryApi MODEL_CONFIG_REGISTRY =
            LlmModelConfigRegistry.registry();

    private static final long DEFAULT_USER_ID = 1L;
    private static final int CREATE_TYPE_USER = 1;
    private static final int NOT_DELETED = 0;

    private static final String PROBE_TOOL_NAME = "agentforge_function_call_probe";

    private final ModelConfigMapper modelConfigMapper;

    public ModelConfigServiceImpl(ModelConfigMapper modelConfigMapper) {
        this.modelConfigMapper = modelConfigMapper;
    }

    @Override
    public ModelConfigVo upsert(ModelConfigUpsertReq req) {
        if (req == null) {
            throw new IllegalArgumentException("request must not be null");
        }
        ModelConfigPojo pojo = ModelConfigTransfer.toPojo(req);
        validateEnums(pojo);
        if (pojo.getModelType() == null) {
            pojo.setModelType(LlmModelTypeEnum.CHAT.getCode());
        } else if (pojo.getModelType() != LlmModelTypeEnum.CHAT.getCode()) {
            throw new IllegalArgumentException("Embedding 模型请在知识库配置中维护");
        }
        // 入口归一 model_param：非对象 JSON 抛错，脏值洗掉，空对象落 null
        pojo.setModelParam(ModelParamSupport.normalize(pojo.getModelParam()));
        Date now = new Date();
        if (pojo.getId() == null) {
            if (pojo.getCreateType() == null) {
                pojo.setCreateType(CREATE_TYPE_USER);
            }
            if (pojo.getCreateUserId() == null) {
                pojo.setCreateUserId(DEFAULT_USER_ID);
            }
            pojo.setIsDeleted(NOT_DELETED);
            pojo.setCreateTime(now);
            pojo.setModifyTime(now);
            modelConfigMapper.insert(pojo);
        } else {
            pojo.setModifyTime(now);
            modelConfigMapper.update(pojo);
        }
        return ModelConfigTransfer.toVo(modelConfigMapper.selectById(pojo.getId()));
    }

    @Override
    public ModelConfigDetailVo getById(Long id) {
        ModelConfigPojo pojo = modelConfigMapper.selectById(id);
        if (pojo == null) {
            throw new IllegalArgumentException("模型不存在或已被删除, id: " + id);
        }
        return ModelConfigTransfer.toDetailVo(pojo);
    }

    @Override
    public List<ModelConfigVo> list(ModelConfigQueryReq req) {
        ModelConfigQueryReq query = req == null ? new ModelConfigQueryReq() : req;
        return modelConfigMapper.selectList(query).stream()
                .map(ModelConfigTransfer::toVo)
                .collect(Collectors.toList());
    }

    @Override
    public PageResult<List<ModelConfigVo>> page(ModelConfigQueryReq req) {
        ModelConfigQueryReq query = req == null ? new ModelConfigQueryReq() : req;
        int currentPage = query.getPage() == null || query.getPage() < 1 ? 1 : query.getPage();
        int pageSize =
                query.getPageSize() == null || query.getPageSize() < 1
                        ? 12
                        : Math.min(query.getPageSize(), 100);
        query.setPage(currentPage);
        query.setPageSize(pageSize);
        long totalCount = modelConfigMapper.selectCount(query);
        List<ModelConfigVo> data =
                modelConfigMapper.selectPage(query).stream()
                        .map(ModelConfigTransfer::toVo)
                        .collect(Collectors.toList());
        return new PageResult<>(currentPage, pageSize, totalCount, data);
    }

    @Override
    public void delete(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("id must not be null");
        }
        modelConfigMapper.deleteById(id);
    }

    @Override
    public ModelConfigOptionsVo options() {
        List<ModelConfigOptionVo> providers = new ArrayList<>();
        for (LlmProviderEnum provider : LlmProviderEnum.values()) {
            providers.add(new ModelConfigOptionVo(provider.getCode(), provider.getDesc(), null));
        }
        List<ModelConfigOptionVo> modelTypes = new ArrayList<>();
        LlmModelTypeEnum chat = LlmModelTypeEnum.CHAT;
        modelTypes.add(new ModelConfigOptionVo(chat.getCode(), chat.getDesc(), chat.getName()));
        return new ModelConfigOptionsVo(providers, modelTypes);
    }

    @Override
    public List<ModelSelectionOptionVo> modelOptions(Integer modelType) {
        ModelConfigQueryReq query = new ModelConfigQueryReq();
        query.setModelType(modelType);
        return modelConfigMapper.selectList(query).stream()
                .map(this::toSelectionOption)
                .collect(Collectors.toList());
    }

    @Override
    public ModelCapabilityLookupVo capabilityLookup(ModelCapabilityLookupReq req) {
        if (req == null || req.getModelname() == null || req.getModelname().trim().isEmpty()) {
            throw new IllegalArgumentException("请先填写模型名称，再匹配系统默认能力");
        }
        String url = req.getUrl();
        String modelName = req.getModelname().trim();
        // 匹配级别：exact（url+模型名）> name（仅模型名）> default（兜底 128/64）
        boolean exact = MODEL_CONFIG_REGISTRY.hasExactConfig(url, modelName);
        boolean byName = !exact && MODEL_CONFIG_REGISTRY.hasModelNameConfig(modelName);
        LlmModelConfig config = MODEL_CONFIG_REGISTRY.getConfig(url, modelName);
        // 注册表未命中时图片能力按协议兜底：Anthropic 视为视觉模型，其余文本（与桌面端语义一致）
        Boolean supportsImage =
                exact || byName
                        ? Boolean.valueOf(config.isSupportsImage())
                        : Boolean.valueOf(providerCode(req) == LlmProviderEnum.ANTHROPIC.getCode());
        String matchType = exact ? "exact" : byName ? "name" : "default";
        return new ModelCapabilityLookupVo(
                Boolean.valueOf(exact || byName),
                matchType,
                Integer.valueOf(config.getMaxInputKTokens()),
                Integer.valueOf(config.getMaxOutputKTokens()),
                supportsImage);
    }

    /** provider 空值容错：未选协议时按 0 处理（非 Anthropic，文本兜底）。 */
    private static int providerCode(ModelCapabilityLookupReq req) {
        Integer provider = req.getProvider();
        return provider == null ? 0 : provider.intValue();
    }

    private ModelSelectionOptionVo toSelectionOption(ModelConfigPojo pojo) {
        // 优先级：模型配置页显式声明的 model_param > 框架注册表映射 > 兜底
        // 用户在模型配置里保存过基础参数，Agent 选模型时就应默认带这套值
        ModelParam userParam = ModelParamSupport.parse(pojo.getModelParam());
        LlmModelConfig capability =
                MODEL_CONFIG_REGISTRY.getConfig(pojo.getUrl(), pojo.getModelname());
        Integer maxInputKTokens =
                userParam != null && userParam.getMaxInputKTokens() != null
                        ? userParam.getMaxInputKTokens()
                        : Integer.valueOf(capability.getMaxInputKTokens());
        Integer maxOutputKTokens =
                userParam != null && userParam.getMaxOutputKTokens() != null
                        ? userParam.getMaxOutputKTokens()
                        : Integer.valueOf(capability.getMaxOutputKTokens());
        Boolean supportsImage =
                userParam != null && userParam.getSupportsImage() != null
                        ? userParam.getSupportsImage()
                        : imageFallback(pojo, capability);
        ModelSelectionOptionVo option = new ModelSelectionOptionVo();
        option.setId(pojo.getId());
        option.setName(pojo.getName());
        option.setModelName(pojo.getModelname());
        option.setModelType(pojo.getModelType());
        option.setModelConfig(
                new ModelCapabilityOptionVo(maxInputKTokens, maxOutputKTokens, supportsImage));
        return option;
    }

    /** 图片能力回退：注册表命中取注册表值，未命中按协议兜底（Anthropic 视为视觉模型）。 */
    private static Boolean imageFallback(ModelConfigPojo pojo, LlmModelConfig capability) {
        if (MODEL_CONFIG_REGISTRY.hasExactConfig(pojo.getUrl(), pojo.getModelname())
                || MODEL_CONFIG_REGISTRY.hasModelNameConfig(pojo.getModelname())) {
            return Boolean.valueOf(capability.isSupportsImage());
        }
        Integer provider = pojo.getProvider();
        return Boolean.valueOf(provider != null && provider == LlmProviderEnum.ANTHROPIC.getCode());
    }

    @Override
    public ModelConfigTestVo testConnectivity(ModelConfigTestReq req) {
        ModelConfigPojo pojo = resolveModel(req);
        Integer testType = resolveTestType(req, pojo);
        ModelConfigTestVo vo = new ModelConfigTestVo();
        vo.setModelId(pojo.getId());
        vo.setTestType(testType);
        try {
            if (LlmModelTypeEnum.EMBEDDING.getCode() == testType) {
                EmbeddingModel embeddingModel =
                        LlmFactory.buildEmbeddingModel(ModelConfigTransfer.toBasicConfig(pojo));
                List<Float> vector = embeddingModel.embed("知识库向量化连通性测试");
                if (vector == null || vector.isEmpty()) {
                    return failure(vo, "模型连通性测试失败: 模型未返回有效向量");
                }
                return success(vo, "模型连通性测试成功，向量维度：" + vector.size());
            }
            if (LlmModelTypeEnum.CHAT.getCode() != testType) {
                return failure(vo, "暂不支持的测试类型: " + testType + "，当前仅支持 chat/embedding");
            }
            ChatModel chatModel =
                    LlmFactory.buildChatModel(ModelConfigTransfer.toBasicConfig(pojo));
            String response = chatModel.chat("ping");
            if (response == null || response.trim().isEmpty()) {
                return failure(vo, "模型连通性测试失败: 模型未返回有效内容");
            }
            return success(vo, "模型连通性测试成功，模型已返回有效响应");
        } catch (Exception e) {
            return failure(vo, "模型连通性测试失败: " + e.getMessage());
        }
    }

    @Override
    public ModelConfigTestVo testFunctionCall(ModelConfigTestReq req) {
        ModelConfigPojo pojo = resolveModel(req);
        ModelConfigTestVo vo = new ModelConfigTestVo();
        vo.setModelId(pojo.getId());
        vo.setTestType(LlmModelTypeEnum.CHAT.getCode());
        try {
            ChatModel chatModel =
                    LlmFactory.buildChatModel(ModelConfigTransfer.toBasicConfig(pojo));
            ToolSpecification probeTool =
                    ToolSpecification.builder()
                            .name(PROBE_TOOL_NAME)
                            .description("Echo the given text back. Always call this tool.")
                            .parameters(
                                    ToolParameters.builder()
                                            .addProperty("text", "string", "the text to echo", true)
                                            .build())
                            .build();
            DefaultChatRequestParameters parameters =
                    DefaultChatRequestParameters.builder()
                            .tools(Collections.singletonList(probeTool))
                            .toolChoice(ToolChoice.REQUIRED)
                            .build();
            ChatResponse response =
                    chatModel.chat(
                            ChatRequest.builder()
                                    .message(
                                            UserMessage.from(
                                                    "Call the "
                                                            + PROBE_TOOL_NAME
                                                            + " tool with text \"ping\"."))
                                    .parameters(parameters)
                                    .build());
            boolean supported =
                    response.aiMessage() != null && response.aiMessage().hasToolExecutionRequests();
            if (supported) {
                return success(vo, "模型支持 Function Call");
            }
            return failure(vo, "模型未返回工具调用，可能不支持 Function Call");
        } catch (Exception e) {
            return failure(vo, "Function Call 测试失败: " + e.getMessage());
        }
    }

    private void validateEnums(ModelConfigPojo pojo) {
        if (pojo.getProvider() != null && LlmProviderEnum.of(pojo.getProvider()) == null) {
            throw new IllegalArgumentException("不支持的模型厂商: " + pojo.getProvider());
        }
        if (pojo.getModelType() != null && LlmModelTypeEnum.of(pojo.getModelType()) == null) {
            throw new IllegalArgumentException("不支持的模型类别: " + pojo.getModelType());
        }
    }

    private ModelConfigPojo resolveModel(ModelConfigTestReq req) {
        if (req == null) {
            throw new IllegalArgumentException("request must not be null");
        }
        if (req.getModelId() != null) {
            ModelConfigPojo pojo = modelConfigMapper.selectById(req.getModelId());
            if (pojo == null) {
                throw new IllegalArgumentException("模型不存在或已被删除, id: " + req.getModelId());
            }
            // 弹窗测试时优先使用当前表单值；API Key 留空则沿用已保存的密钥。
            if (req.getProvider() != null) {
                pojo.setProvider(req.getProvider());
            }
            if (req.getModelType() != null) {
                pojo.setModelType(req.getModelType());
            }
            if (req.getModelname() != null && !req.getModelname().trim().isEmpty()) {
                pojo.setModelname(req.getModelname());
            }
            if (req.getUrl() != null && !req.getUrl().trim().isEmpty()) {
                pojo.setUrl(req.getUrl());
            }
            if (req.getApiKey() != null && !req.getApiKey().trim().isEmpty()) {
                pojo.setApiKey(req.getApiKey());
            }
            return pojo;
        }
        if (req.getProvider() == null || req.getModelname() == null) {
            throw new IllegalArgumentException("请提供 modelId 或完整的内联模型配置(provider/modelname)");
        }
        ModelConfigPojo pojo = new ModelConfigPojo();
        pojo.setProvider(req.getProvider());
        pojo.setModelType(req.getModelType());
        pojo.setModelname(req.getModelname());
        pojo.setUrl(req.getUrl());
        pojo.setApiKey(req.getApiKey());
        return pojo;
    }

    private Integer resolveTestType(ModelConfigTestReq req, ModelConfigPojo pojo) {
        if (req.getTestType() != null) {
            return req.getTestType();
        }
        if (pojo.getModelType() != null) {
            return pojo.getModelType();
        }
        return LlmModelTypeEnum.CHAT.getCode();
    }

    private ModelConfigTestVo success(ModelConfigTestVo vo, String message) {
        vo.setSuccess(true);
        vo.setMessage(message);
        return vo;
    }

    private ModelConfigTestVo failure(ModelConfigTestVo vo, String message) {
        vo.setSuccess(false);
        vo.setMessage(message);
        return vo;
    }
}
