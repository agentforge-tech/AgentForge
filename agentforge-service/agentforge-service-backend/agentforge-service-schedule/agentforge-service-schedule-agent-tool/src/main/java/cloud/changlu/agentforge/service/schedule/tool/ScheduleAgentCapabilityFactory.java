package cloud.changlu.agentforge.service.schedule.tool;

import cloud.changlu.agentforge.service.schedule.tool.domain.permission.PermissionRule;
import cloud.changlu.agentforge.service.schedule.tool.domain.permission.PermissionBehavior;
import cloud.changlu.agentforge.service.schedule.tool.domain.capability.CapabilityToolAssembly;
import cloud.changlu.agentforge.service.schedule.tool.domain.context.ScheduleAgentToolContext;
import cloud.changlu.agentforge.service.schedule.tool.spi.ScheduleToolPrincipal;
import cloud.changlu.agentforge.service.schedule.tool.ScheduleExpressionCompiler;
import cloud.changlu.agentforge.service.schedule.tool.ScheduleManagementTool;
import cloud.changlu.agentforge.service.schedule.tool.ScheduleToolFacade;
import cloud.changlu.agentforge.service.schedule.tool.ScheduleToolTransactionService;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleTaskShadeService;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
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
 * 本类保持 JDK8 语法。
 */
@Component
public class ScheduleAgentCapabilityFactory {
    private static final String SYSTEM_PROMPT =
            "\n\n## 定时任务管理\n\n"
                    + "你具备 AgentForge 平台级、持久化的定时任务管理能力。用户要求创建、查询、修改、\n"
                    + "冻结、恢复、删除、重跑或查看定时任务时，必须优先使用以下 Schedule Tools：\n\n"
                    + "- list_schedule_tasks\n"
                    + "- create_schedule_task\n"
                    + "- update_schedule_task\n"
                    + "- set_schedule_task_state\n"
                    + "- delete_schedule_task\n"
                    + "- list_schedule_runs\n"
                    + "- rerun_schedule_run\n"
                    + "- get_schedule_run_result\n\n"
                    + "定时任务的 prompt 是触发时交给当前 Agent 执行的自然语言任务指令，\n"
                    + "不是需要常驻运行的命令或脚本。\n\n"
                    + "名称不唯一时，先调用 list_schedule_tasks，再使用 ask_user 让用户选择。\n"
                    + "时间表达含糊或缺少执行内容时，使用 ask_user 补充。\n"
                    + "普通自然语言周期优先使用 ONCE、DAILY、WEEKLY、MONTHLY。\n"
                    + "只有用户明确提供或要求自定义 Cron 时才使用 CRON，并使用 Spring 六段格式，\n"
                    + "不接受 Unix 五段 Cron。\n\n"
                    + "写操作会进入统一审批。不要在调用 Tool 前额外询问一次是否确认。\n"
                    + "重跑返回“已提交”不代表已经执行完成。\n";
    private static final Set<String> READ_TOOLS =
            Collections.unmodifiableSet(
                    new HashSet<String>(
                            Arrays.asList(
                                    "list_schedule_tasks",
                                    "list_schedule_runs",
                                    "get_schedule_run_result")));
    private static final List<String> WRITE_TOOLS =
            Collections.unmodifiableList(
                    Arrays.asList(
                            "create_schedule_task",
                            "update_schedule_task",
                            "set_schedule_task_state",
                            "delete_schedule_task",
                            "rerun_schedule_run"));
    private final IAiAgentTaskShadeService agentTaskService;
    private final IScheduleTaskShadeService taskService;
    private final IScheduleJobService jobService;
    private final ScheduleExpressionCompiler compiler;
    private final ScheduleToolTransactionService transactionService;
    private final ScheduleToolPrincipal principal;
    private final ObjectMapper objectMapper;

    public ScheduleAgentCapabilityFactory(
            IAiAgentTaskShadeService agentTaskService,
            IScheduleTaskShadeService taskService,
            IScheduleJobService jobService,
            ScheduleExpressionCompiler compiler,
            ScheduleToolTransactionService transactionService,
            ScheduleToolPrincipal principal,
            ObjectMapper objectMapper) {
        this.agentTaskService = agentTaskService;
        this.taskService = taskService;
        this.jobService = jobService;
        this.compiler = compiler;
        this.transactionService = transactionService;
        this.principal = principal;
        this.objectMapper = objectMapper;
    }

    /**
     * 为当前 Agent 构建定时任务能力。
     *
     * @param context 服务端创建的可信上下文，不能使用模型参数替代
     * @return 包含 Tool、Prompt、只读声明和写操作审批规则的通用 Assembly；能力关闭时返回空 Assembly
     */
    public CapabilityToolAssembly buildToolAssembly(ScheduleAgentToolContext context) {
        if (context == null || !context.isScheduleEnabled()) {
            return CapabilityToolAssembly.builder().build();
        }
        ScheduleToolFacade facade =
                new ScheduleToolFacade(
                        context,
                        agentTaskService,
                        taskService,
                        jobService,
                        compiler,
                        transactionService,
                        objectMapper);
        // 空 ruleContent 表示匹配该 Tool 的全部调用；AUTO 下所有定时任务写操作必须先进入统一审批链路。
        List<PermissionRule> rules = new ArrayList<PermissionRule>();
        for (String name : WRITE_TOOLS) {
            rules.add(
                    PermissionRule.builder()
                            .toolName(name)
                            .ruleContent("")
                            .behavior(PermissionBehavior.ASK)
                            .source("SCHEDULE_CAPABILITY")
                            .description("定时任务写操作需要用户确认")
                            .build());
        }
        return CapabilityToolAssembly.builder()
                .tools(
                        Collections.<Object>singletonList(
                                new ScheduleManagementTool(facade, principal, objectMapper)))
                .permissionRules(rules)
                .readOnlyToolNames(READ_TOOLS)
                .systemPrompt(SYSTEM_PROMPT)
                .build();
    }
}
