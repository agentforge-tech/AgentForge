package cloud.changlu.agentforge.service.schedule.web;

import cloud.changlu.agentforge.service.schedule.common.ResponseResult;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskPageReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleTaskShadeService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/schedule/task")
public class ScheduleTaskController {

    @Autowired private IScheduleTaskShadeService scheduleTaskShadeService;

    @Autowired private IAiAgentTaskShadeService aiAgentTaskShadeService;

    /** 提交调度任务：路径携带草稿 ID，提交所需完整结构（含 taskConf）由草稿服务封装， 周期任务服务只接收“准备好的包装参数”。 */
    @PostMapping("/submit/{taskId}")
    public ResponseResult<Integer> submitTask(@PathVariable("taskId") Long taskId) {
        return ResponseResult.success(
                scheduleTaskShadeService.submitTask(
                        aiAgentTaskShadeService.buildSubmitReq(taskId)));
    }

    @PostMapping("/page")
    public ResponseResult<PageResult<List<ScheduleTaskVo>>> pageTasks(
            @RequestBody ScheduleTaskPageReq req) {
        return ResponseResult.success(scheduleTaskShadeService.pageTasks(req));
    }

    @PostMapping("/offline/{id}")
    public ResponseResult<Integer> offlineTask(@PathVariable("id") Long id) {
        return ResponseResult.success(scheduleTaskShadeService.offlineTask(id));
    }

    @PostMapping("/schedule-type/{taskId}")
    public ResponseResult<Integer> updateScheduleType(
            @PathVariable("taskId") Long taskId,
            @RequestParam("scheduleType") Integer scheduleType) {
        return ResponseResult.success(
                scheduleTaskShadeService.updateScheduleTypeByAgentTaskId(taskId, scheduleType));
    }
}
