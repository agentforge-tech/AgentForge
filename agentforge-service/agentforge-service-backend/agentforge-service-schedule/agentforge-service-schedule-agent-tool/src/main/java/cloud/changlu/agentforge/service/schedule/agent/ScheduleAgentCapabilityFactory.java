package cloud.changlu.agentforge.service.schedule.agent;

import cloud.changlu.agentforge.ai.agent.permission.config.PermissionRule;
import cloud.changlu.agentforge.ai.agent.permission.decision.PermissionBehavior;
import cloud.changlu.agentforge.ai.sandbox.agent.api.capability.CapabilityToolAssembly;
import cloud.changlu.agentforge.service.schedule.agent.context.ScheduleAgentToolContext;
import cloud.changlu.agentforge.service.schedule.agent.context.ScheduleToolPrincipal;
import cloud.changlu.agentforge.service.schedule.agent.tool.ScheduleExpressionCompiler;
import cloud.changlu.agentforge.service.schedule.agent.tool.ScheduleManagementTool;
import cloud.changlu.agentforge.service.schedule.agent.tool.ScheduleToolFacade;
import cloud.changlu.agentforge.service.schedule.agent.tool.ScheduleToolTransactionService;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleTaskShadeService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * AI 原生定时任务能力的唯一装配入口。
 *
 * <p>根据当前会话的可信 {@link ScheduleAgentToolContext} 创建有状态边界的 {@link
 * ScheduleManagementTool}，并集中声明系统提示词、只读 Tool 和写操作 ASK 规则。 返回平台通用的 {@link CapabilityToolAssembly}，使
 * Sandbox Agent Factory 无需依赖 schedule 模块的业务类型。
 *
 * <p>能力关闭时返回空 Assembly，不注册 Prompt、Tool 或权限规则；AUTO 模式下所有写操作 统一进入权限审批，只读查询保持直接执行。
 */
@Component
@RequiredArgsConstructor
public class ScheduleAgentCapabilityFactory {
    private static final String SYSTEM_PROMPT =
            """

            ## 平台定时任务管理

            你具备 AgentForge 平台级、持久化的定时任务管理能力。用户要求创建、查询、修改、
            冻结、恢复、删除、重跑或查看定时任务时，必须优先使用以下平台 Schedule Tools：

            - list_schedule_tasks
            - create_schedule_task
            - update_schedule_task
            - set_schedule_task_state
            - delete_schedule_task
            - list_schedule_runs
            - rerun_schedule_run
            - get_schedule_run_result

            平台定时任务和沙箱操作系统定时器是两种不同能力。用户表达“创建定时任务”、
            “每天执行”、“定时运行”、“周期执行”或“稍后执行”等意图时：

            1. 必须使用平台 Schedule Tool。
            2. 禁止使用 Bash、Python、nohup、sleep 循环、crontab、cron、systemd 或 at
               创建替代性调度器。
            3. 不要检查沙箱是否安装 cron，也不要因为沙箱缺少 cron 而拒绝创建平台定时任务。
            4. 不要要求用户前往 AgentForge 控制台手工配置。
            5. 定时任务的 prompt 是触发时交给当前 Agent 执行的自然语言任务指令，
               不是需要常驻运行的 Shell 命令或脚本。
            6. 只有用户明确要求“在沙箱内部创建脚本定时器”时，才允许使用沙箱工具实现，
               并需要提醒其不具备平台定时任务的持久化保证。

            名称不唯一时，先调用 list_schedule_tasks，再使用 ask_user 让用户选择。
            时间表达含糊或缺少执行内容时，使用 ask_user 补充。
            普通自然语言周期优先使用 ONCE、DAILY、WEEKLY、MONTHLY。
            只有用户明确提供或要求自定义 Cron 时才使用 CRON，并使用 Spring 六段格式，
            不接受 Unix 五段 Cron。

            写操作会由平台统一进入权限审批。不要在调用 Tool 前额外询问一次是否确认。
            重跑返回“已提交”不代表已经执行完成。
            """;
    private static final Set<String> READ_TOOLS =
            Set.of("list_schedule_tasks", "list_schedule_runs", "get_schedule_run_result");
    private static final List<String> WRITE_TOOLS =
            List.of(
                    "create_schedule_task",
                    "update_schedule_task",
                    "set_schedule_task_state",
                    "delete_schedule_task",
                    "rerun_schedule_run");
    private final IAiAgentTaskShadeService agentTaskService;
    private final IScheduleTaskShadeService taskService;
    private final IScheduleJobService jobService;
    private final ScheduleExpressionCompiler compiler;
    private final ScheduleToolTransactionService transactionService;
    private final ScheduleToolPrincipal principal;

    /**
     * 为当前 Agent 构建定时任务能力。
     *
     * @param context 服务端创建的可信上下文，不能使用模型参数替代
     * @return 包含 Tool、Prompt、只读声明和写操作审批规则的通用 Assembly；能力关闭时返回空 Assembly
     */
    public CapabilityToolAssembly buildToolAssembly(ScheduleAgentToolContext context) {
        if (context == null || !context.isScheduleEnabled())
            return CapabilityToolAssembly.builder().build();
        ScheduleToolFacade facade =
                new ScheduleToolFacade(
                        context,
                        agentTaskService,
                        taskService,
                        jobService,
                        compiler,
                        transactionService);
        // 空 ruleContent 表示匹配该 Tool 的全部调用；AUTO 下所有定时任务写操作必须先进入统一审批链路。
        List<PermissionRule> rules =
                WRITE_TOOLS.stream()
                        .map(
                                name ->
                                        PermissionRule.builder()
                                                .toolName(name)
                                                .ruleContent("")
                                                .behavior(PermissionBehavior.ASK)
                                                .source("SCHEDULE_CAPABILITY")
                                                .description("定时任务写操作需要用户确认")
                                                .build())
                        .toList();
        return CapabilityToolAssembly.builder()
                .tools(List.of(new ScheduleManagementTool(facade, principal)))
                .permissionRules(rules)
                .readOnlyToolNames(READ_TOOLS)
                .systemPrompt(SYSTEM_PROMPT)
                .build();
    }
}
