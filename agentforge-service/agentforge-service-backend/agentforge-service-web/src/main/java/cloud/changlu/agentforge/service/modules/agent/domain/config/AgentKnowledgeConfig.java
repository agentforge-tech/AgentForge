package cloud.changlu.agentforge.service.modules.agent.domain.config;

import java.util.List;

/**
 * Agent 关联知识库配置。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class AgentKnowledgeConfig {

    /** 关联知识库ID列表（ai_knowledge_base.id）。 */
    private List<Long> knowledgeIds;

    /** 知识库检索模式：tool（工具检索，默认）/ rag（自动检索增强）。 */
    private String mode;

    public List<Long> getKnowledgeIds() {
        return knowledgeIds;
    }

    public void setKnowledgeIds(List<Long> knowledgeIds) {
        this.knowledgeIds = knowledgeIds;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }
}
