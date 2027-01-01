package cloud.changlu.agentforge.service.modules.agent.runtime.mode.react;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AnswerStylePromptTest {
    @Test
    public void appendsCitationContractWithoutReplacingExistingInstructions() {
        String rules = AnswerStylePrompt.appendSystemPrompt(null);
        assertTrue(rules.contains("句中、句末或段末"));
        assertEquals(rules, AnswerStylePrompt.appendSystemPrompt(""));
        assertEquals("角色与工具\n\n" + rules, AnswerStylePrompt.appendSystemPrompt("角色与工具"));
        for (String token :
                new String[] {"[[cite:type|title|url]]", "yuque", "knowledge", "github", "web"}) {
            assertTrue(rules.contains(token));
        }
    }
}
