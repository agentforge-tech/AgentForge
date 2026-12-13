package cloud.changlu.agentforge.service.schedule.agent.approval.formatter;

import cloud.changlu.agentforge.ai.sandbox.agent.api.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.ai.sandbox.agent.api.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.agent.context.ScheduleToolPrincipal;
import cloud.changlu.agentforge.service.schedule.agent.tool.ScheduleExpressionCompiler;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ScheduleToolApprovalDescriptionFormatterTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final ScheduleToolPrincipal principal =
            new ScheduleToolPrincipal() {
                @Override
                public <T> T call(Long trustedUserId, java.util.function.Supplier<T> action) {
                    return action.get();
                }
            };
    private final ScheduleApprovalDescriptionSupport support =
            new ScheduleApprovalDescriptionSupport(
                    mock(IAiAgentTaskShadeService.class),
                    mock(IScheduleJobService.class),
                    new ScheduleExpressionCompiler(mapper),
                    mapper,
                    principal);

    @Test
    void describesCustomCronAndEscapesModelArguments() {
        CreateScheduleApprovalDescriptionFormatter formatter =
                new CreateScheduleApprovalDescriptionFormatter(support);
        ToolApprovalDescription value =
                formatter.format(
                        ToolApprovalDescriptionContext.builder()
                                .toolName("create_schedule_task")
                                .arguments(
                                        Map.of(
                                                "taskName", "**危险**",
                                                "prompt", "执行检查",
                                                "schedule",
                                                        Map.of(
                                                                "type",
                                                                "CRON",
                                                                "cronExpression",
                                                                "0 0 9 ? * MON-FRI")))
                                .build());
        assertTrue(value.getReasonMarkdown().contains("创建定时任务"));
        assertTrue(value.getReasonMarkdown().contains("\\*\\*危险\\*\\*"));
        assertTrue(value.getReasonMarkdown().contains("0 0 9 ? \\* MON-FRI"));
        assertTrue(value.getReasonMarkdown().contains("未来执行"));
    }
}
