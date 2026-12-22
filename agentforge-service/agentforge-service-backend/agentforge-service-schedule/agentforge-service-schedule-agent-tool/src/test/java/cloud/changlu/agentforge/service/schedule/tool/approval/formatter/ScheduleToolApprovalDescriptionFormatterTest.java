package cloud.changlu.agentforge.service.schedule.tool.approval.formatter;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.tool.spi.ScheduleToolPrincipal;
import cloud.changlu.agentforge.service.schedule.tool.ScheduleExpressionCompiler;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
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
                                        args(
                                                "taskName", "**危险**",
                                                "prompt", "执行检查",
                                                "schedule",
                                                        args(
                                                                "type", "CRON",
                                                                "cronExpression", "0 0 9 ? * MON-FRI")))
                                .build());
        assertTrue(value.getReasonMarkdown().contains("创建定时任务"));
        assertTrue(value.getReasonMarkdown().contains("\\*\\*危险\\*\\*"));
        assertTrue(value.getReasonMarkdown().contains("0 0 9 ? \\* MON-FRI"));
        assertTrue(value.getReasonMarkdown().contains("未来执行"));
    }

    private static Map<String, Object> args(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return map;
    }
}
