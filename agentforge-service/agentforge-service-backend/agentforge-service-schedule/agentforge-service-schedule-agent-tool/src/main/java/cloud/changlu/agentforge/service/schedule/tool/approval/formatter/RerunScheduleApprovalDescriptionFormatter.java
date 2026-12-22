package cloud.changlu.agentforge.service.schedule.tool.approval.formatter;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobVo;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;

import java.util.Map;

/** 实例重跑审批：展示真实实例、原状态和重复执行风险。 */
public class RerunScheduleApprovalDescriptionFormatter
        extends AbstractScheduleApprovalDescriptionFormatter {
    public RerunScheduleApprovalDescriptionFormatter(ScheduleApprovalDescriptionSupport support) {
        super(support);
    }

    @Override
    public String toolName() {
        return "rerun_schedule_run";
    }

    @Override
    public ToolApprovalDescription format(ToolApprovalDescriptionContext context) {
        Map<String, Object> args = context.getArguments();
        ScheduleJobVo run =
                support.run(
                        context.getUserId(), context.getAid(), support.longValue(args, "runId"));
        ScheduleTaskVo task =
                support.taskByScheduleTaskId(
                        context.getUserId(), context.getAid(), run.getTaskId());
        String name = task != null ? task.getTaskName() : run.getTaskName();
        StringBuilder out = new StringBuilder("确认重跑定时任务实例");
        if (name != null) out.append(" **“").append(support.escape(name)).append("”**");
        out.append("。");
        field(out, "计划时间", support.escape(run.getCycTime()));
        field(
                out,
                "当前状态",
                support.escape(
                        run.getStatusDesc() != null
                                ? run.getStatusDesc()
                                : String.valueOf(run.getStatus())));
        out.append("\n\n> 可能产生重复写入或通知；提交成功不代表已执行完成。");
        return result(out.toString());
    }
}
