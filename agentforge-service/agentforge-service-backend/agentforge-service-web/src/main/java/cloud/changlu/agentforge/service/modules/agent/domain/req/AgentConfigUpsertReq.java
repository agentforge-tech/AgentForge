package cloud.changlu.agentforge.service.modules.agent.domain.req;

import cloud.changlu.agentforge.service.modules.agent.domain.config.AgentCapabilityConfig;
import cloud.changlu.agentforge.service.modules.agent.domain.config.PluginConfig;

/** Agent 新增/修改请求。 */
public class AgentConfigUpsertReq {

    private Long id;
    private String name;
    private Integer type;
    private String description;
    private String avatar;
    private Long modelId;
    private Integer maxInputToken;
    private Integer maxOutputToken;
    private String systemPrompt;
    private Integer chatMemoryType;
    private Integer chatMemoryMaxMessages;
    private PluginConfig pluginConfig;
    private AgentCapabilityConfig capabilityConfig;
    private java.util.List<Long> knowledgeIds;
    private Boolean submitVersion;
    private String versionRemark;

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

    public Integer getType() {
        return type;
    }

    public void setType(Integer type) {
        this.type = type;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public Long getModelId() {
        return modelId;
    }

    public void setModelId(Long modelId) {
        this.modelId = modelId;
    }

    public Integer getMaxInputToken() {
        return maxInputToken;
    }

    public void setMaxInputToken(Integer maxInputToken) {
        this.maxInputToken = maxInputToken;
    }

    public Integer getMaxOutputToken() {
        return maxOutputToken;
    }

    public void setMaxOutputToken(Integer maxOutputToken) {
        this.maxOutputToken = maxOutputToken;
    }

    public String getSystemPrompt() {
        return systemPrompt;
    }

    public void setSystemPrompt(String systemPrompt) {
        this.systemPrompt = systemPrompt;
    }

    public Integer getChatMemoryType() {
        return chatMemoryType;
    }

    public void setChatMemoryType(Integer chatMemoryType) {
        this.chatMemoryType = chatMemoryType;
    }

    public Integer getChatMemoryMaxMessages() {
        return chatMemoryMaxMessages;
    }

    public void setChatMemoryMaxMessages(Integer chatMemoryMaxMessages) {
        this.chatMemoryMaxMessages = chatMemoryMaxMessages;
    }

    public PluginConfig getPluginConfig() {
        return pluginConfig;
    }

    public void setPluginConfig(PluginConfig pluginConfig) {
        this.pluginConfig = pluginConfig;
    }

    public AgentCapabilityConfig getCapabilityConfig() {
        return capabilityConfig;
    }

    public void setCapabilityConfig(AgentCapabilityConfig capabilityConfig) {
        this.capabilityConfig = capabilityConfig;
    }

    public java.util.List<Long> getKnowledgeIds() {
        return knowledgeIds;
    }

    public void setKnowledgeIds(java.util.List<Long> knowledgeIds) {
        this.knowledgeIds = knowledgeIds;
    }

    public Boolean getSubmitVersion() {
        return submitVersion;
    }

    public void setSubmitVersion(Boolean submitVersion) {
        this.submitVersion = submitVersion;
    }

    public String getVersionRemark() {
        return versionRemark;
    }

    public void setVersionRemark(String versionRemark) {
        this.versionRemark = versionRemark;
    }
}
