package cloud.changlu.agentforge.service.knowledge.support;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** {@link KnowledgeSearchScorer} 关键词与加权评分。 */
public class KnowledgeSearchScorerTest {

    @Test
    public void shouldPreferExactTitleMatch() {
        double exact = KnowledgeSearchScorer.keywordScore("用户注册流程", "正文", "用户注册流程");
        double prefix = KnowledgeSearchScorer.keywordScore("用户注册流程说明", "正文", "用户注册流程");
        double contains = KnowledgeSearchScorer.keywordScore("快速用户注册流程", "正文", "用户注册流程");
        double none = KnowledgeSearchScorer.keywordScore("其它文档", "正文", "用户注册流程");
        assertEquals(1D, exact, 1e-6);
        assertTrue(prefix > contains);
        assertTrue(contains > none);
        assertEquals(0D, none, 1e-6);
    }

    @Test
    public void shouldBoostWhenTitleAndContentBothMatch() {
        // 标题仅包含关键词(0.88) 且正文也命中时获得叠加加成；标题精确命中已封顶为 1
        double titleOnly = KnowledgeSearchScorer.keywordScore("参考注册流程说明", "无关正文", "注册流程");
        double both = KnowledgeSearchScorer.keywordScore("参考注册流程说明", "注册流程很详细", "注册流程");
        assertTrue(both > titleOnly);
    }

    @Test
    public void shouldNormalizeWeightsAndClamp() {
        double weighted = KnowledgeSearchScorer.weightedScore(1D, 0D, 0.6D, 0.4D);
        assertEquals(0.6D, weighted, 1e-6);
        double fallback = KnowledgeSearchScorer.weightedScore(1D, 0D, 0D, 0D);
        assertEquals(0.6D, fallback, 1e-6);
        assertEquals(1D, KnowledgeSearchScorer.weightedScore(2D, 2D, 1D, 1D), 1e-6);
    }

    @Test
    public void shouldBuildSnippetAroundKeyword() {
        String content = "前面很多无关内容...关键词语义检索...后面很多内容";
        String snippet = KnowledgeSearchScorer.buildSnippet(content, "关键词", 100);
        assertTrue(snippet.contains("关键词"));
    }

    @Test
    public void shouldStripMarkdownSyntax() {
        String normalized =
                KnowledgeSearchScorer.normalizeSnippetText(
                        "# 标题\n![img](x.png) [链接](http://a) **加粗**");
        assertTrue(normalized.contains("标题"));
        assertTrue(normalized.contains("链接"));
        assertTrue(!normalized.contains("!["));
    }
}
