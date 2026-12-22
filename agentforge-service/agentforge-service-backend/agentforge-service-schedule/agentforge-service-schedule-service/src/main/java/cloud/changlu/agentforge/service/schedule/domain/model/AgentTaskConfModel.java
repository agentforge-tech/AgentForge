package cloud.changlu.agentforge.service.schedule.domain.model;

import lombok.Data;

/**
 * Agent 类型任务执行配置模型，对应 {@code schedule_task_shade.task_conf}（task_type=1）。
 *
 * <p>即原平铺列 {@code aid} + {@code point_desc} 的 JSON 收拢形态，与 {@link ScheduleConfModel}
 * （何时触发）互补：本模型承载"触发后执行什么"。
 */
@Data
public class AgentTaskConfModel {

    /** Agent 唯一标识，执行时用于解析 Agent 运行时配置。 */
    private String aid;

    /** 触发时交给 Agent 执行的任务 Prompt。 */
    private String pointDesc;

    /** 可选：指定执行模型 ID；为空时使用 Agent 默认模型。 */
    private Long modelId;

    /** 可选：指定执行工作空间 ID；为空时使用默认工作空间。 */
    private Long workspaceId;
}
