package cloud.changlu.agentforge.service.modules.agent.runtime.context;

import cloud.changlu.agentforge.service.modules.agent.enums.AgentRunScene;

/** Agent 初始化上下文。 */
public class AgentInitContext {
    public static final String WEBSITE_CHANNEL_ID = "-1";
    private String aid;
    private String agentName;
    private String agentConfig;
    private boolean debug;

    /** 执行场景编码，取值见 {@link AgentRunScene}；为空时按 {@link AgentRunScene#INTERACTIVE} 处理。 */
    private Integer scene;

    private String channelId;

    public static Builder builder() {
        return new Builder();
    }

    public String getAid() {
        return aid;
    }

    public String getAgentName() {
        return agentName;
    }

    public String getAgentConfig() {
        return agentConfig;
    }

    public boolean isDebug() {
        return debug;
    }

    /** 执行场景编码，可能为空。 */
    public Integer getScene() {
        return scene;
    }

    /** 解析后的执行场景，空值或未知编码按交互式场景兜底。 */
    public AgentRunScene resolveScene() {
        return AgentRunScene.fromCodeOrDefault(scene);
    }

    public String getNormalizedChannelId() {
        return channelId == null || channelId.trim().isEmpty() ? WEBSITE_CHANNEL_ID : channelId;
    }

    public static class Builder {
        private final AgentInitContext context = new AgentInitContext();

        public Builder aid(String aid) {
            context.aid = aid;
            return this;
        }

        public Builder agentName(String agentName) {
            context.agentName = agentName;
            return this;
        }

        public Builder agentConfig(String agentConfig) {
            context.agentConfig = agentConfig;
            return this;
        }

        public Builder debug(boolean debug) {
            context.debug = debug;
            return this;
        }

        /** 设置执行场景编码，取值见 {@link AgentRunScene}。 */
        public Builder scene(Integer scene) {
            context.scene = scene;
            return this;
        }

        public Builder channelId(String channelId) {
            context.channelId = channelId;
            return this;
        }

        public AgentInitContext build() {
            return context;
        }
    }
}
