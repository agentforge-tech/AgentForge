package cloud.changlu.agentforge.service.knowledge.support;

import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** {@link MarkdownHeaderTextSplitter} 标题切分与合并行为。 */
public class MarkdownHeaderTextSplitterTest {

    private final MarkdownHeaderTextSplitter splitter = new MarkdownHeaderTextSplitter();

    @Test
    public void shouldSplitByHeadersAndKeepHeadingMetadata() {
        String markdown = "# 一级标题\n内容一\n## 二级标题\n内容二\n### 三级标题\n内容三";
        Map<String, Object> base = new HashMap<String, Object>();
        base.put("knowledge_id", 1L);
        List<MarkdownHeaderTextSplitter.Segment> segments = splitter.split(markdown, base);
        assertTrue(segments.size() >= 2);
        MarkdownHeaderTextSplitter.Segment second = segments.get(1);
        assertEquals("二级标题", second.getMetadata().get("h2"));
        assertEquals("一级标题", second.getMetadata().get("h1"));
        assertEquals(1L, second.getMetadata().get("knowledge_id"));
    }

    @Test
    public void shouldNotSplitInsideCodeFence() {
        String markdown = "# 标题\n```\n# 这不是标题\n```\n正文";
        List<MarkdownHeaderTextSplitter.Segment> segments =
                splitter.split(markdown, new HashMap<String, Object>());
        assertEquals(1, segments.size());
        assertTrue(segments.get(0).getText().contains("# 这不是标题"));
    }

    @Test
    public void shouldSplitOversizeSegment() {
        StringBuilder big = new StringBuilder("# 标题\n");
        for (int i = 0; i < 500; i++) {
            big.append("word").append(i).append(" ");
        }
        MarkdownHeaderTextSplitter small =
                new MarkdownHeaderTextSplitter(
                        new HashMap<String, String>() {
                            {
                                put("#", "h1");
                            }
                        },
                        200);
        List<MarkdownHeaderTextSplitter.Segment> segments =
                small.split(big.toString(), new HashMap<String, Object>());
        assertTrue(segments.size() > 1);
        for (MarkdownHeaderTextSplitter.Segment segment : segments) {
            assertTrue(segment.getText().length() <= 200);
        }
    }

    @Test
    public void shouldReturnEmptyForBlankText() {
        assertTrue(splitter.split("  ", new HashMap<String, Object>()).isEmpty());
        assertTrue(splitter.split(null, new HashMap<String, Object>()).isEmpty());
    }
}
