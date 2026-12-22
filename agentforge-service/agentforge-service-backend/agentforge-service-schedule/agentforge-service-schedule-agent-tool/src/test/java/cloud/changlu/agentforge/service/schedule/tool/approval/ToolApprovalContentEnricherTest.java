package cloud.changlu.agentforge.service.schedule.tool.approval;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;
import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescriptionContext;
import cloud.changlu.agentforge.service.schedule.tool.spi.ToolApprovalDescriptionFormatter;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolApprovalContentEnricherTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void enrichesPermissionApprovalForKnownScheduleTool() {
        ToolApprovalContentEnricher enricher = enricher("create_schedule_task");
        Map<String, Object> interrupt = permissionInterrupt("create_schedule_task");

        enricher.enrichItem(interrupt, 1L, "agt_1");

        Object approval = interrupt.get("approval");
        assertNotNull(approval);
        Map<?, ?> approvalMap = (Map<?, ?>) approval;
        assertEquals("md-create_schedule_task", approvalMap.get("markdown"));
        assertEquals("<b>create_schedule_task</b>", approvalMap.get("html"));
    }

    @Test
    void skipsUnknownTool() {
        ToolApprovalContentEnricher enricher = enricher("create_schedule_task");
        Map<String, Object> interrupt = permissionInterrupt("bash");

        enricher.enrichItem(interrupt, 1L, "agt_1");

        assertFalse(interrupt.containsKey("approval"));
    }

    @Test
    void skipsNonPermissionInterrupt() {
        ToolApprovalContentEnricher enricher = enricher("create_schedule_task");
        Map<String, Object> interrupt = permissionInterrupt("create_schedule_task");
        interrupt.put("type", "ASK_USER");

        enricher.enrichItem(interrupt, 1L, "agt_1");

        assertFalse(interrupt.containsKey("approval"));
    }

    @Test
    void enrichesContentList() {
        ToolApprovalContentEnricher enricher = enricher("create_schedule_task");
        Map<String, Object> content = new LinkedHashMap<String, Object>();
        content.put(
                "interrupts",
                Arrays.asList(
                        permissionInterrupt("create_schedule_task"),
                        permissionInterrupt("bash")));

        enricher.enrichContent(content, 1L, "agt_1");

        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> interrupts =
                (java.util.List<Map<String, Object>>) content.get("interrupts");
        assertTrue(interrupts.get(0).containsKey("approval"));
        assertFalse(interrupts.get(1).containsKey("approval"));
    }

    private static ToolApprovalContentEnricher enricher(final String supportedTool) {
        ToolApprovalDescriptionFormatter formatter =
                new ToolApprovalDescriptionFormatter() {
                    @Override
                    public String toolName() {
                        return supportedTool;
                    }

                    @Override
                    public ToolApprovalDescription format(ToolApprovalDescriptionContext context) {
                        return ToolApprovalDescription.builder()
                                .reasonMarkdown("md-" + supportedTool)
                                .reasonHtml("<b>" + supportedTool + "</b>")
                                .build();
                    }
                };
        ScheduleApprovalDescriptionResolver resolver =
                new ScheduleApprovalDescriptionResolver(Arrays.asList(formatter));
        return new ToolApprovalContentEnricher(resolver, OBJECT_MAPPER);
    }

    private static Map<String, Object> permissionInterrupt(String toolName) {
        Map<String, Object> toolRequest = new LinkedHashMap<String, Object>();
        toolRequest.put("name", toolName);
        toolRequest.put("arguments", "{\"taskName\":\"daily\",\"prompt\":\"do it\"}");
        Map<String, Object> interrupt = new LinkedHashMap<String, Object>();
        interrupt.put("type", "PERMISSION_APPROVAL");
        interrupt.put("toolRequest", toolRequest);
        return interrupt;
    }
}
