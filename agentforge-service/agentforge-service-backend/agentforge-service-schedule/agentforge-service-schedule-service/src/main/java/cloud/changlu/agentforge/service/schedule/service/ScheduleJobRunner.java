package cloud.changlu.agentforge.service.schedule.service;

import cloud.changlu.agentforge.service.schedule.domain.vo.JobClient;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobRunResultVo;

/**
 * 周期任务执行器：按任务类型（schedule_task_shade.task_type）路由到具体实现。
 *
 * <p>当前唯一实现为 Agent 类型（task_type=1）；后续新任务类型（MCP/HTTP 等）新增 Runner 实现并在 {@link #supports(Integer)}
 * 中声明支持的类型即可，无需改动调度框架。
 */
public interface ScheduleJobRunner {

    /** 声明支持的任务类型编码（见 ScheduleTaskTypeEnum）。 */
    boolean supports(Integer taskType);

    ScheduleJobRunResultVo run(JobClient jobClient) throws Exception;
}
