package cloud.changlu.agentforge.service.schedule.web;

import cloud.changlu.agentforge.service.schedule.common.ResponseResult;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobPageReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobRerunReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobDetailVo;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobVo;
import cloud.changlu.agentforge.service.schedule.exception.ScheduleValidationException;
import cloud.changlu.agentforge.service.schedule.service.IJobBuildService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

@RestController
@RequestMapping("/api/schedule/job")
public class ScheduleJobController {

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Autowired private IScheduleJobService scheduleJobService;

    @Autowired private IJobBuildService jobBuildService;

    @PostMapping("/page")
    public ResponseResult<PageResult<List<ScheduleJobVo>>> pageJobs(
            @RequestBody ScheduleJobPageReq req) {
        return ResponseResult.success(scheduleJobService.pageJobs(req));
    }

    @PostMapping("/rerun")
    public ResponseResult<Integer> rerunJob(@RequestBody ScheduleJobRerunReq req) {
        return ResponseResult.success(scheduleJobService.rerunJob(req.getId()));
    }

    @GetMapping("/detail/{id}")
    public ResponseResult<ScheduleJobDetailVo> getJobDetail(@PathVariable("id") Long id) {
        return ResponseResult.success(scheduleJobService.getJobDetail(id));
    }

    @GetMapping("/log/{jobId}")
    public ResponseResult<String> getJobLogInfo(@PathVariable("jobId") String jobId) {
        return ResponseResult.success(scheduleJobService.getJobLogInfo(jobId));
    }

    @PostMapping("/build-immediate/{taskId}")
    public ResponseResult<Integer> buildImmediateInstances(@PathVariable("taskId") Long taskId) {
        return ResponseResult.success(jobBuildService.buildImmediateInstances(taskId));
    }

    @PostMapping("/build-day/{taskId}")
    public ResponseResult<Integer> buildTaskInstances(
            @PathVariable("taskId") Long taskId, @RequestParam("date") String date) {
        LocalDate targetDate;
        try {
            targetDate = LocalDate.parse(date, DATE_FORMATTER);
        } catch (DateTimeParseException e) {
            throw new ScheduleValidationException("日期格式非法，请使用yyyy-MM-dd", e);
        }
        return ResponseResult.success(jobBuildService.buildTaskInstances(taskId, targetDate, true));
    }

    @PostMapping("/build-day")
    public ResponseResult<Integer> buildTargetDayInstances(@RequestParam("date") String date) {
        LocalDate targetDate;
        try {
            targetDate = LocalDate.parse(date, DATE_FORMATTER);
        } catch (DateTimeParseException e) {
            throw new ScheduleValidationException("日期格式非法，请使用yyyy-MM-dd", e);
        }
        return ResponseResult.success(jobBuildService.buildTargetDayInstances(targetDate));
    }
}
