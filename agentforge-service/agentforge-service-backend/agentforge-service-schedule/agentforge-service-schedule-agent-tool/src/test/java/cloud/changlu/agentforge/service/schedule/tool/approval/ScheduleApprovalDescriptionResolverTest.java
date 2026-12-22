package cloud.changlu.agentforge.service.schedule.tool.approval;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.tool.spi.ToolApprovalDescriptionFormatter;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleApprovalDescriptionResolverTest {

    @Test
    void resolvesMatchingFormatter() {
        ScheduleApprovalDescriptionResolver resolver =
                new ScheduleApprovalDescriptionResolver(
                        Arrays.asList(formatter("create_schedule_task", false)));

        assertTrue(resolver.supports("create_schedule_task"));
        ToolApprovalDescription description =
                resolver.resolve(
                        "create_schedule_task",
                        1L,
                        "agt_1",
                        Collections.<String, Object>emptyMap());

        assertEquals("md-create_schedule_task", description.getReasonMarkdown());
        assertEquals("<b>create_schedule_task</b>", description.getReasonHtml());
    }

    @Test
    void unsupportedToolReturnsNull() {
        ScheduleApprovalDescriptionResolver resolver =
                new ScheduleApprovalDescriptionResolver(
                        Arrays.asList(formatter("create_schedule_task", false)));

        assertFalse(resolver.supports("bash"));
        assertNull(
                resolver.resolve(
                        "bash", 1L, "agt_1", Collections.<String, Object>emptyMap()));
    }

    @Test
    void formatterFailureIsSwallowed() {
        ScheduleApprovalDescriptionResolver resolver =
                new ScheduleApprovalDescriptionResolver(
                        Arrays.asList(formatter("delete_schedule_task", true)));

        assertNull(
                resolver.resolve(
                        "delete_schedule_task",
                        1L,
                        "agt_1",
                        Collections.<String, Object>emptyMap()));
    }

    private static ToolApprovalDescriptionFormatter formatter(
            final String toolName, final boolean fail) {
        return new ToolApprovalDescriptionFormatter() {
            @Override
            public String toolName() {
                return toolName;
            }

            @Override
            public ToolApprovalDescription format(ToolApprovalDescriptionContext context) {
                if (fail) {
                    throw new IllegalStateException("boom");
                }
                return ToolApprovalDescription.builder()
                        .reasonMarkdown("md-" + toolName)
                        .reasonHtml("<b>" + toolName + "</b>")
                        .build();
            }
        };
    }
}
