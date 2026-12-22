package cloud.changlu.agentforge.service.schedule.tool.domain.capability;

import cloud.changlu.agentforge.service.schedule.tool.domain.permission.PermissionBehavior;
import cloud.changlu.agentforge.service.schedule.tool.domain.permission.PermissionRule;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentCapabilityContributionTest {

    @Test
    void collectsToolsPromptAndRulesFromStandardCapabilities() {
        PermissionRule rule =
                PermissionRule.builder()
                        .toolName("create_schedule_task")
                        .ruleContent("")
                        .behavior(PermissionBehavior.ASK)
                        .build();
        CapabilityToolAssembly first =
                CapabilityToolAssembly.builder()
                        .tools(Arrays.<Object>asList("tool-a"))
                        .permissionRules(Collections.singletonList(rule))
                        .systemPrompt("prompt-a")
                        .build();
        CapabilityToolAssembly second =
                CapabilityToolAssembly.builder()
                        .tools(Arrays.<Object>asList("tool-b", "tool-c"))
                        .systemPrompt("")
                        .build();

        AgentCapabilityContribution contribution =
                AgentCapabilityContribution.collect(first, second);

        assertEquals(3, contribution.getTools().size());
        assertEquals(1, contribution.getPermissionRules().size());
        assertTrue(contribution.getSystemPrompt().contains("prompt-a"));
    }

    @Test
    void acceptsCustomAgentCapabilityImplementation() {
        AgentCapability custom =
                new AgentCapability() {
                    @Override
                    public List<Object> getTools() {
                        return Arrays.<Object>asList("custom-tool");
                    }

                    @Override
                    public String getSystemPrompt() {
                        return "custom-prompt";
                    }
                };

        AgentCapabilityContribution contribution =
                AgentCapabilityContribution.collect(custom);

        assertFalse(contribution.isEmpty());
        assertEquals(1, contribution.getTools().size());
        assertEquals("custom-prompt", contribution.getSystemPrompt());
    }

    @Test
    void emptyCapabilityProducesEmptyContribution() {
        AgentCapabilityContribution contribution =
                AgentCapabilityContribution.collect(
                        CapabilityToolAssembly.builder().build());

        assertTrue(contribution.isEmpty());
    }
}
