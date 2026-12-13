package cloud.changlu.agentforge.service.modules.agent.enums;

/** Agent 执行场景，用于区分交互式与非交互式运行，决定权限审批策略。 */
public enum AgentRunScene {

    /** 交互式场景：用户可以实时审批工具调用，允许产生 HITL 中断。 */
    INTERACTIVE(1, "交互式场景"),

    /** 定时任务等无人值守场景：没有人工审批，仅显式放行的工具可执行，不产生 HITL 中断。 */
    SCHEDULED(2, "定时任务无人值守场景");

    private final int code;
    private final String description;

    AgentRunScene(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    /** 是否无人值守场景。 */
    public boolean isUnattended() {
        return this == SCHEDULED;
    }

    /** 按编码解析场景，未知编码或空值返回 {@code null}。 */
    public static AgentRunScene fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (AgentRunScene scene : values()) {
            if (scene.code == code) {
                return scene;
            }
        }
        return null;
    }

    /** 按编码解析场景，空值或未知编码按 {@link #INTERACTIVE} 兜底。 */
    public static AgentRunScene fromCodeOrDefault(Integer code) {
        AgentRunScene scene = fromCode(code);
        return scene == null ? INTERACTIVE : scene;
    }
}
