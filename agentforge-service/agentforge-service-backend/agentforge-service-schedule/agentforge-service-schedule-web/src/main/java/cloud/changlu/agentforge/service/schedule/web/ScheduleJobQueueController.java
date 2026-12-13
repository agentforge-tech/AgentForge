package cloud.changlu.agentforge.service.schedule.web;

import cloud.changlu.agentforge.service.schedule.common.ResponseResult;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.dto.ScheduleJobQueueSummaryDto;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobQueuePageReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobQueueVo;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobQueueService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/schedule/job-queue")
public class ScheduleJobQueueController {

    @Autowired private IScheduleJobQueueService scheduleJobQueueService;

    @PostMapping("/page")
    public ResponseResult<PageResult<List<ScheduleJobQueueVo>>> pageJobQueues(
            @RequestBody ScheduleJobQueuePageReq req) {
        return ResponseResult.success(scheduleJobQueueService.pageJobQueues(req));
    }

    @PostMapping("/summary")
    public ResponseResult<List<ScheduleJobQueueSummaryDto>> summarizeJobQueues(
            @RequestBody(required = false) ScheduleJobQueuePageReq req) {
        return ResponseResult.success(scheduleJobQueueService.summarizeJobQueues(req));
    }
}
