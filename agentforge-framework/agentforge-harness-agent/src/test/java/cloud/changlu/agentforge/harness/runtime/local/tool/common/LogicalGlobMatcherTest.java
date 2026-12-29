package cloud.changlu.agentforge.harness.runtime.local.tool.common;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LogicalGlobMatcherTest {

    @Test
    public void matchesDoubleStarAcrossDirectories() {
        LogicalGlobMatcher matcher = new LogicalGlobMatcher("**/*.java");
        assertTrue(matcher.matches("Demo.java"));
        assertTrue(matcher.matches("src/main/Demo.java"));
        assertTrue(matcher.matches("a/b/c/Demo.java"));
        assertFalse(matcher.matches("src/main/Demo.txt"));
    }

    @Test
    public void matchesSingleStarOnlyWithinSegment() {
        LogicalGlobMatcher matcher = new LogicalGlobMatcher("src/*.java");
        assertTrue(matcher.matches("src/Demo.java"));
        assertFalse(matcher.matches("src/main/Demo.java"));
    }

    @Test
    public void acceptsBackslashesInPatternAndPath() {
        LogicalGlobMatcher matcher = new LogicalGlobMatcher("src\\**\\*.java");
        assertTrue(matcher.matches("src\\main\\Demo.java"));
        assertTrue(matcher.matches("src\\main\\java\\Demo.java"));
    }

    @Test
    public void supportsQuestionMarkCharacterClassAndBraces() {
        assertTrue(new LogicalGlobMatcher("file?.txt").matches("file1.txt"));
        assertFalse(new LogicalGlobMatcher("file?.txt").matches("file10.txt"));
        assertTrue(new LogicalGlobMatcher("file[0-9].txt").matches("file7.txt"));
        assertTrue(new LogicalGlobMatcher("*.{java,kt}").matches("Demo.kt"));
        assertFalse(new LogicalGlobMatcher("*.{java,kt}").matches("Demo.py"));
    }

    @Test
    public void supportsNonAsciiDirectories() {
        LogicalGlobMatcher matcher = new LogicalGlobMatcher("文档/**/*.md");
        assertTrue(matcher.matches("文档/设计/方案.md"));
        assertFalse(matcher.matches("其他/设计/方案.md"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsBlankPattern() {
        new LogicalGlobMatcher(" ");
    }
}
