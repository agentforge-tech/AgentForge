package cloud.changlu.agentforge.service.schedule.domain.req;

import lombok.Data;

/**
 * 周期任务提交请求：承载构建 {@code schedule_task_shade} 所需的完整结构。
 *
 * <p>调用方（Controller / Agent 工具链）先从 Agent 任务草稿取数并组装本对象，再交由 {@code
 * IScheduleTaskShadeService#submitTask(ScheduleTaskSubmitReq)} 完成克隆提交； Service 内不再以裸 taskId 自行拼装字段。
 *
 * <p>{@link #taskConf} 由调用方传递：当前 Agent 类型即 {@code {aid, pointDesc}}；后续新增任务类型（MCP/HTTP 等）时， 调用方按
 * task_type 组装对应结构的 taskConf 传入即可，req 本身无需增加平铺字段。
 */
@Data
public class ScheduleTaskSubmitReq {

    /** Agent 任务草稿 ID，对应 schedule_task_shade.task_id。 */
    private Long taskId;

    /**
     * 任务执行配置 JSON（触发后执行什么），由调用方传递。
     *
     * <p>Agent 类型（task_type=1）即 {@code {aid, pointDesc}}。为空时由 Service 侧 {@code buildTaskConf(aid,
     * pointDesc)} 按平铺字段兜底构建，保证提交链路永远有合法 task_conf 落库。
     */
    private String taskConf;

    /** Agent 唯一标识：写入 task_conf.aid 与冗余列 aid。 */
    private String aid;

    /** 任务名称。 */
    private String taskName;

    /** 任务用户 ID。 */
    private String userId;

    /** 目标任务 Prompt：写入 task_conf.pointDesc。 */
    private String pointDesc;

    /** 调度配置 JSON（何时触发）。 */
    private String scheduleConf;

    /** 调度状态：0 正常，1 冻结。 */
    private Integer scheduleType;
}
