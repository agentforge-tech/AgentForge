package cloud.changlu.agentforge.service.schedule.domain.vo;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

/**
 * 周期实例执行载荷：调度框架与任务执行器（{@code ScheduleJobRunner}）之间的通用契约。
 *
 * <p>只承载执行所需的业务字段（含原始 {@code taskConf} 字符串），<b>不暴露 schedule_job / schedule_task_shade 等 DB
 * POJO</b>；Runner 按自身任务类型把 taskConf 解析为自己的配置模型， 实现调度框架与具体任务配置模型解耦（新增 MCP/HTTP 等任务类型无需改动载荷与框架）。
 */
@Getter
@Builder
public class JobClient {

    /** 实例唯一ID（调度/执行/追踪关联口径，同 schedule_job.jobId）。 */
    private final String jobId;

    /** 任务ID（schedule_task_shade.id）。 */
    private final Long taskId;

    /** 任务类型（Runner 路由维度；载荷携带后路由免查库）。 */
    private final Integer taskType;

    /** 实例归属 Agent 兜底值（执行优先取任务配置中的 aid）。 */
    private final String aid;

    /** 用户上下文（实例优先，回退任务）。 */
    private final String userId;

    /** 计划时间（观测日志用）。 */
    private final String cycTime;

    /** 任务执行配置原始 JSON（schedule_task_shade.task_conf），由 Runner 解析为自己的配置模型。 */
    private final String taskConf;

    /** 受理凭证（受理成功后回填，memoryId + "_" + executionId）。 */
    @Setter private String applicationId;
}
