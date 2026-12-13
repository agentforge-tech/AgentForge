package cloud.changlu.agentforge.service.schedule.web;

import cloud.changlu.agentforge.service.schedule.common.ResponseResult;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskPageReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskUpsertReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/schedule/agent-task")
public class ScheduleAgentTaskController {

    @Autowired private IAiAgentTaskShadeService aiAgentTaskShadeService;

    @PostMapping("/upsert")
    public ResponseResult<Long> upsertTask(@RequestBody ScheduleTaskUpsertReq req) {
        return ResponseResult.success(aiAgentTaskShadeService.upsertTask(req));
    }

    @PostMapping("/page")
    public ResponseResult<PageResult<List<ScheduleTaskVo>>> pageTasks(
            @RequestBody ScheduleTaskPageReq req) {
        return ResponseResult.success(aiAgentTaskShadeService.pageTasks(req));
    }

    @PostMapping("/delete/{id}")
    public ResponseResult<Void> deleteTask(@PathVariable("id") Long id) {
        aiAgentTaskShadeService.deleteTask(id);
        return ResponseResult.success(null);
    }
}
