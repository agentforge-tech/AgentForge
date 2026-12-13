package cloud.changlu.agentforge.service.schedule.service;

import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.dto.ScheduleJobQueueSummaryDto;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobQueuePageReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobQueueVo;

import java.util.List;

/** schedule_job_queue 队列表查询服务。 */
public interface IScheduleJobQueueService {

    PageResult<List<ScheduleJobQueueVo>> pageJobQueues(ScheduleJobQueuePageReq req);

    /** 按资源队列汇总各阶段数量，供队列概览展示。 */
    List<ScheduleJobQueueSummaryDto> summarizeJobQueues(ScheduleJobQueuePageReq req);
}
