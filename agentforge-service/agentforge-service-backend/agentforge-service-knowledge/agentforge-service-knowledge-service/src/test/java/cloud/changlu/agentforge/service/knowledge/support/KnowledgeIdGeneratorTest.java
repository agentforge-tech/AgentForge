package cloud.changlu.agentforge.service.knowledge.support;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** {@link KnowledgeIdGenerator} 唯一性验证。 */
public class KnowledgeIdGeneratorTest {

    @Test
    public void shouldGenerateUniqueIds() {
        Set<String> ids = new HashSet<String>();
        for (int i = 0; i < 1000; i++) {
            assertTrue(ids.add(KnowledgeIdGenerator.nextId()));
        }
        assertEquals(1000, ids.size());
    }

    @Test
    public void shouldGenerateShortUuid() {
        String uuid = KnowledgeIdGenerator.nextUuid();
        assertTrue(uuid.length() <= 32);
        assertTrue(uuid.matches("[0-9a-z]+"));
    }
}
