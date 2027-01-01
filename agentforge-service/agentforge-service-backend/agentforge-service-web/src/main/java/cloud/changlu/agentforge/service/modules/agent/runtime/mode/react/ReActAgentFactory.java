package cloud.changlu.agentforge.service.modules.agent.runtime.mode.react;

import cloud.changlu.agentforge.agent.ReActAgent;
import cloud.changlu.agentforge.agent.component.governance.PermissionInterruptModule;
import cloud.changlu.agentforge.agent.component.governance.interrupt.spi.AgentInterruptStore;
import cloud.changlu.agentforge.agent.component.governance.permission.domain.PermissionMode;
import cloud.changlu.agentforge.agent.component.middleware.IAgentMiddleware;
import cloud.changlu.agentforge.agent.component.tool.local.LocalToolFactory;
import cloud.changlu.agentforge.agent.config.LlmModelConfig;
import cloud.changlu.agentforge.agent.config.LlmModelConfigRegistry;
import cloud.changlu.agentforge.agent.config.LlmModelConfigRegistryApi;
import cloud.changlu.agentforge.agent.domain.pojo.AgentSettings;
import cloud.changlu.agentforge.agent.extend.middlewares.LoggingIAgentMiddleware;
import cloud.changlu.agentforge.agent.extend.middlewares.compact.CompactSummarizationMiddleware;
import cloud.changlu.agentforge.agent.extend.middlewares.read.middleware.ReadArtifactMiddleware;
import cloud.changlu.agentforge.agent.extend.middlewares.read.tool.ReadResourceTool;
import cloud.changlu.agentforge.agent.extend.middlewares.todoplan.tool.TodoPlanTool;
import cloud.changlu.agentforge.model.registry.LlmFactory;
import cloud.changlu.agentforge.model.registry.config.LlmBasicConfig;
import cloud.changlu.agentforge.model.registry.constant.ChatModelProperties;
import cloud.changlu.agentforge.model.tool.ToolExecutor;
import cloud.changlu.agentforge.model.tool.execution.ToolService;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeBaseMapper;
import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeDocumentMapper;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeVectorConfigService;
import cloud.changlu.agentforge.service.knowledge.service.agent.KnowledgesTool;
import cloud.changlu.agentforge.service.knowledge.vector.KnowledgeEmbeddingFactory;
import cloud.changlu.agentforge.service.modules.agent.domain.config.AgentModelConfig;
import cloud.changlu.agentforge.service.modules.agent.domain.config.PluginConfig;
import cloud.changlu.agentforge.service.modules.agent.domain.config.StandardAgentConfig;
import cloud.changlu.agentforge.service.modules.agent.enums.AgentRunScene;
import cloud.changlu.agentforge.service.modules.agent.middleware.ServiceStreamingMiddleware;
import cloud.changlu.agentforge.service.modules.agent.middleware.SessionLifecycleMiddleware;
import cloud.changlu.agentforge.service.modules.agent.middleware.append.UserMessageAppendMiddleware;
import cloud.changlu.agentforge.service.modules.agent.middleware.compact.ServiceCompactSummarizationMiddleware;
import cloud.changlu.agentforge.service.modules.agent.middleware.todoplan.ServiceTodoPlanMiddleware;
import cloud.changlu.agentforge.service.modules.agent.runtime.mode.react.memory.factory.ChatMemoryProviderFactory;
import cloud.changlu.agentforge.service.modules.model.dao.ModelConfigMapper;
import cloud.changlu.agentforge.service.modules.model.domain.ModelConfigPojo;
import cloud.changlu.agentforge.service.modules.model.domain.transfer.ModelConfigTransfer;
import cloud.changlu.agentforge.service.modules.model.enums.LlmProviderEnum;
import cloud.changlu.agentforge.service.modules.plugins.http.component.agent.HttpAgentToolLoader;
import cloud.changlu.agentforge.service.modules.plugins.local.component.agent.LocalAgentToolLoader;
import cloud.changlu.agentforge.service.modules.plugins.mcp.component.agent.McpAgentToolLoader;
import cloud.changlu.agentforge.service.modules.trace.middleware.AgentForgeTraceMiddleware;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Standard ReAct Agent 工厂，负责装配模型、记忆、工具及默认中间件。 */
@Component
public class ReActAgentFactory {

    private static final LlmModelConfigRegistryApi MODEL_CONFIG_REGISTRY =
            LlmModelConfigRegistry.registry();

    private final ModelConfigMapper modelConfigMapper;
    private final UserMessageAppendMiddleware userMessageAppendMiddleware;
    private final SessionLifecycleMiddleware sessionLifecycleMiddleware;
    private final ServiceStreamingMiddleware streamingMiddleware;
    private final AgentForgeTraceMiddleware agentTraceMiddleware;
    private final ChatMemoryProviderFactory chatMemoryProviderFactory;
    private final McpAgentToolLoader mcpAgentToolLoader;
    private final HttpAgentToolLoader httpAgentToolLoader;
    private final LocalAgentToolLoader localAgentToolLoader;
    private final TodoPlanTool todoPlanTool;
    private final ServiceTodoPlanMiddleware todoPlanMiddleware;
    private final AgentInterruptStore agentInterruptStore;
    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final KnowledgeDocumentMapper knowledgeDocumentMapper;
    private final KnowledgeVectorConfigService knowledgeVectorConfigService;
    private final KnowledgeEmbeddingFactory knowledgeEmbeddingFactory;

    public ReActAgentFactory(
            ModelConfigMapper modelConfigMapper,
            UserMessageAppendMiddleware userMessageAppendMiddleware,
            SessionLifecycleMiddleware sessionLifecycleMiddleware,
            ServiceStreamingMiddleware streamingMiddleware,
            AgentForgeTraceMiddleware agentTraceMiddleware,
            ChatMemoryProviderFactory chatMemoryProviderFactory,
            McpAgentToolLoader mcpAgentToolLoader,
            HttpAgentToolLoader httpAgentToolLoader,
            LocalAgentToolLoader localAgentToolLoader,
            TodoPlanTool todoPlanTool,
            ServiceTodoPlanMiddleware todoPlanMiddleware,
            AgentInterruptStore agentInterruptStore,
            KnowledgeBaseMapper knowledgeBaseMapper,
            KnowledgeDocumentMapper knowledgeDocumentMapper,
            KnowledgeVectorConfigService knowledgeVectorConfigService,
            KnowledgeEmbeddingFactory knowledgeEmbeddingFactory) {
        this.modelConfigMapper = modelConfigMapper;
        this.userMessageAppendMiddleware = userMessageAppendMiddleware;
        this.sessionLifecycleMiddleware = sessionLifecycleMiddleware;
        this.streamingMiddleware = streamingMiddleware;
        this.agentTraceMiddleware = agentTraceMiddleware;
        this.chatMemoryProviderFactory = chatMemoryProviderFactory;
        this.mcpAgentToolLoader = mcpAgentToolLoader;
        this.httpAgentToolLoader = httpAgentToolLoader;
        this.localAgentToolLoader = localAgentToolLoader;
        this.todoPlanTool = todoPlanTool;
        this.todoPlanMiddleware = todoPlanMiddleware;
        this.agentInterruptStore = agentInterruptStore;
        this.knowledgeBaseMapper = knowledgeBaseMapper;
        this.knowledgeDocumentMapper = knowledgeDocumentMapper;
        this.knowledgeVectorConfigService = knowledgeVectorConfigService;
        this.knowledgeEmbeddingFactory = knowledgeEmbeddingFactory;
    }

    public ReActAgent createReActAgent(String agentName, StandardAgentConfig standardAgentConfig) {
        return createReActAgent(agentName, standardAgentConfig, false, null);
    }

    public ReActAgent createReActAgent(
            String agentName, StandardAgentConfig standardAgentConfig, boolean isDebug) {
        return createReActAgent(agentName, standardAgentConfig, isDebug, null);
    }

    /**
     * 创建 Standard ReAct Agent。
     *
     * @param agentName Agent 名称
     * @param standardAgentConfig Agent 配置
     * @param isDebug 是否调试实例
     * @param scene 执行场景编码，取值见 {@link AgentRunScene}。无人值守场景（如定时任务）使用 {@link
     *     PermissionMode#DONT_ASK}，仅显式 ALLOW 放行、其余拒绝，不产生等待人工审批的 HITL 中断； 其余场景使用 {@link
     *     PermissionMode#DEFAULT}，按规则判定并允许产生审批中断。
     */
    public ReActAgent createReActAgent(
            String agentName,
            StandardAgentConfig standardAgentConfig,
            boolean isDebug,
            Integer scene) {
        return createReActAgent(agentName, standardAgentConfig, isDebug, scene, true);
    }

    ReActAgent createReActAgent(
            String agentName,
            StandardAgentConfig standardAgentConfig,
            boolean isDebug,
            Integer scene,
            boolean websiteChannel) {
        if (standardAgentConfig == null || standardAgentConfig.getChatModel() == null) {
            throw new IllegalArgumentException("StandardAgentConfig.chatModel 不能为空");
        }
        AgentModelConfig chatModelConfig = standardAgentConfig.getChatModel();
        ModelConfigPojo modelConfig = modelConfigMapper.selectById(chatModelConfig.getLlmModelId());
        if (modelConfig == null) {
            throw new IllegalArgumentException("对话模型不存在或已被删除");
        }
        LlmBasicConfig llmConfig = ModelConfigTransfer.toBasicConfig(modelConfig);
        LlmModelConfig modelAdvancedConfig =
                MODEL_CONFIG_REGISTRY.getConfig(llmConfig.getUrl(), llmConfig.getModelName());
        // 默认模型返回思考
        ChatModelProperties chatModelProperties =
                ChatModelProperties.builder()
                        .timeout(2 * 60 * 60)
                        .maxTokens(
                                toActualTokens(
                                        chatModelConfig.getMaxOutputKTokens(),
                                        modelAdvancedConfig.getMaxOutputTokens()))
                        .returnThinking(true)
                        .build();
        llmConfig.setProps(chatModelProperties.toProperties());
        CompactSummarizationMiddleware compactSummarizationMiddleware =
                new ServiceCompactSummarizationMiddleware(
                        CompactSummarizationMiddleware.CompactConfig.builder()
                                .maxContextTokens(
                                        toActualTokens(
                                                chatModelConfig.getMaxInputKTokens(),
                                                modelAdvancedConfig.getMaxInputTokens()))
                                .build(),
                        streamingMiddleware,
                        sessionLifecycleMiddleware,
                        isDebug);
        boolean requiresInlineImage =
                modelConfig.getProvider() != null
                        && modelConfig.getProvider() == LlmProviderEnum.ANTHROPIC.getCode();
        ReadArtifactMiddleware readArtifactMiddleware =
                ReadArtifactMiddleware.builder()
                        .supportsImage(modelAdvancedConfig.isSupportsImage())
                        .requiresInlineImage(requiresInlineImage)
                        .build();
        List<IAgentMiddleware> middlewares = new ArrayList<IAgentMiddleware>();
        middlewares.add(userMessageAppendMiddleware);
        middlewares.add(readArtifactMiddleware);
        middlewares.add(compactSummarizationMiddleware);
        middlewares.add(new LoggingIAgentMiddleware());
        middlewares.add(streamingMiddleware);
        middlewares.add(sessionLifecycleMiddleware);
        boolean todoEnabled = standardAgentConfig.isPlanEnabled();
        if (todoEnabled) {
            middlewares.add(todoPlanMiddleware);
        }
        middlewares.add(agentTraceMiddleware);
        String systemPrompt = standardAgentConfig.getSystemPrompt();
        boolean useAnswerStyle =
                websiteChannel && !AgentRunScene.fromCodeOrDefault(scene).isUnattended();
        KnowledgesTool knowledgesTool = null;
        if (!standardAgentConfig.knowledgeIds().isEmpty()
                && knowledgeBaseMapper != null
                && knowledgeDocumentMapper != null) {
            knowledgesTool =
                    new KnowledgesTool(
                            standardAgentConfig.knowledgeIds(),
                            knowledgeBaseMapper,
                            knowledgeDocumentMapper,
                            knowledgeVectorConfigService,
                            knowledgeEmbeddingFactory);
            if (knowledgesTool.getAvailableKnowledgeBases().isEmpty()) {
                knowledgesTool = null;
            } else {
                systemPrompt = knowledgesTool.combineSystemPrompt(systemPrompt, useAnswerStyle);
            }
        }
        if (todoEnabled) {
            systemPrompt = TodoPlanTool.appendSystemPrompt(systemPrompt);
        }
        if (useAnswerStyle) {
            systemPrompt = AnswerStylePrompt.appendSystemPrompt(systemPrompt);
        }
        ReActAgent.ReActAgentBuilder builder =
                ReActAgent.builder()
                        .agentName(agentName)
                        .agentSettings(
                                AgentSettings.builder().maxSteps(10000).aiCallRetry(3).build())
                        .systemPrompt(systemPrompt)
                        .chatModel(LlmFactory.buildChatModel(llmConfig))
                        .streamingChatModel(LlmFactory.buildStreamChatModel(llmConfig))
                        .chatMemoryProvider(
                                chatMemoryProviderFactory.getChatMemoryProvider(
                                        standardAgentConfig.getChatMemoryConfig()))
                        .middlewares(middlewares)
                        .toolService(
                                buildToolService(standardAgentConfig, todoEnabled, knowledgesTool));
        if (standardAgentConfig.isAskUserEnabled()) {
            // 交互式场景用 DEFAULT：只执行规则，显式 ASK 规则或 ask_user 才产生中断；
            // 无人值守场景（如定时任务）用 DONT_ASK：仅显式 ALLOW 放行，其余直接拒绝，不产生等待人工的 HITL 中断。
            PermissionMode permissionMode =
                    AgentRunScene.fromCodeOrDefault(scene).isUnattended()
                            ? PermissionMode.BYPASS
                            : PermissionMode.DEFAULT;
            builder.permissionInterruptModule(
                    PermissionInterruptModule.builder()
                            .activePermissionMode(permissionMode)
                            .interruptStore(agentInterruptStore)
                            .enableAskUser()
                            .build());
        }
        return builder.build();
    }

    private static Integer toActualTokens(Integer kTokens, Integer defaultValue) {
        if (kTokens == null || kTokens <= 0) {
            return defaultValue;
        }
        long actual = (long) kTokens * 1000L;
        return actual > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) actual;
    }

    private ToolService buildToolService(
            StandardAgentConfig standardAgentConfig,
            boolean todoEnabled,
            KnowledgesTool knowledgesTool) {
        ToolService toolService = new ToolService();
        // 关联知识库工具（多知识库检索、文档详情、目录浏览）
        if (knowledgesTool != null) {
            Map<ToolSpecification, ToolExecutor> knowledgeTools =
                    LocalToolFactory.buildLocalToolsWithThought(
                            Collections.<Object>singletonList(knowledgesTool), true);
            if (!knowledgeTools.isEmpty()) {
                toolService.tools(knowledgeTools);
            }
        }
        // 无状态读取资源工具：识图 / 网页链接引用，核心搭配readArtifactMiddleware 来完成使用
        toolService.tools(
                LocalToolFactory.buildLocalToolsWithThought(
                        Collections.<Object>singletonList(ReadResourceTool.builder().build()),
                        true));
        if (todoEnabled) {
            toolService.tools(
                    LocalToolFactory.buildLocalToolsWithThought(
                            Collections.<Object>singletonList(todoPlanTool), true));
        }
        PluginConfig pluginConfig = standardAgentConfig.getPluginConfig();
        // 本地内置插件工具（插件化，替代原 openReachTools 硬编码）
        Map<ToolSpecification, ToolExecutor> localTools =
                localAgentToolLoader.loadWithThought(
                        pluginConfig == null ? null : pluginConfig.getLocalPlugins(), true);
        if (!localTools.isEmpty()) {
            toolService.tools(localTools);
        }
        // HTTP 插件工具加载
        Map<ToolSpecification, ToolExecutor> httpTools =
                httpAgentToolLoader.loadWithThought(
                        pluginConfig == null ? null : pluginConfig.getHttpPlugins(), true);
        if (!httpTools.isEmpty()) {
            toolService.tools(httpTools);
        }
        // MCP 工具按 Server 粒度降级，单个 Server 失败不阻断 Agent 构建。
        Map<ToolSpecification, ToolExecutor> mcpTools =
                mcpAgentToolLoader.loadWithThought(
                        pluginConfig == null ? null : pluginConfig.getMcpPlugins(), true);
        if (!mcpTools.isEmpty()) {
            toolService.tools(mcpTools);
        }
        return toolService;
    }
}
