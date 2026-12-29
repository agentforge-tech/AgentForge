package cloud.changlu.agentforge.service.knowledge.support;

import java.util.Locale;

/**
 * 知识库混合检索评分器：关键词评分强调标题命中，语义评分使用向量相似度，按权重合并。
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class KnowledgeSearchScorer {

    private KnowledgeSearchScorer() {}

    public static double keywordScore(String title, String content, String keyword) {
        String normalizedKeyword = normalize(keyword);
        if (normalizedKeyword.isEmpty()) {
            return 0D;
        }
        double titleScore = titleScore(normalize(title), normalizedKeyword);
        double contentScore = contentScore(normalize(content), normalizedKeyword);
        double score = Math.max(titleScore, contentScore);
        if (titleScore > 0D && contentScore > 0D) {
            score += 0.05D;
        }
        return clamp(score);
    }

    public static double weightedScore(
            double keywordScore,
            double semanticScore,
            double keywordWeight,
            double semanticWeight) {
        double safeKeywordWeight = Math.max(0D, keywordWeight);
        double safeSemanticWeight = Math.max(0D, semanticWeight);
        double weightSum = safeKeywordWeight + safeSemanticWeight;
        if (weightSum <= 0D) {
            safeKeywordWeight = KnowledgeConstants.DEFAULT_KEYWORD_WEIGHT;
            safeSemanticWeight = KnowledgeConstants.DEFAULT_SEMANTIC_WEIGHT;
            weightSum = safeKeywordWeight + safeSemanticWeight;
        }
        return clamp(keywordScore) * safeKeywordWeight / weightSum
                + clamp(semanticScore) * safeSemanticWeight / weightSum;
    }

    private static double titleScore(String title, String keyword) {
        if (title.equals(keyword)) {
            return 1D;
        }
        if (title.startsWith(keyword)) {
            return 0.95D;
        }
        if (title.contains(keyword)) {
            return 0.88D;
        }
        return 0D;
    }

    private static double contentScore(String content, String keyword) {
        int matchIndex = content.indexOf(keyword);
        if (matchIndex < 0) {
            return 0D;
        }
        int occurrences = 0;
        while (matchIndex >= 0 && occurrences < 6) {
            occurrences++;
            matchIndex = content.indexOf(keyword, matchIndex + keyword.length());
        }
        return 0.62D + Math.min(5, occurrences - 1) * 0.02D;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static double clamp(double value) {
        return Math.max(0D, Math.min(1D, value));
    }

    /** 生成搜索摘要。 */
    public static String buildSnippet(String content, String keyword, int maxLength) {
        if (content == null || content.trim().isEmpty()) {
            return "";
        }
        String plain = normalizeSnippetText(content);
        if (keyword == null || keyword.trim().isEmpty()) {
            return truncate(plain, maxLength);
        }
        int matchIndex =
                plain.toLowerCase(Locale.ROOT).indexOf(keyword.trim().toLowerCase(Locale.ROOT));
        if (matchIndex < 0) {
            return truncate(plain, maxLength);
        }
        int start = Math.max(0, matchIndex - 45);
        int end = Math.min(plain.length(), matchIndex + keyword.length() + 75);
        String snippet =
                (start > 0 ? "..." : "")
                        + plain.substring(start, end)
                        + (end < plain.length() ? "..." : "");
        return truncate(snippet, maxLength);
    }

    public static String normalizeSnippetText(String content) {
        return content.replaceAll("!\\[[^]]*]\\([^)]*\\)", " ")
                .replaceAll("\\[([^]]+)]\\([^)]*\\)", "$1")
                .replaceAll("<[^>]+>", " ")
                .replaceAll("[#>*_`~\\-]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength) + "...";
    }
}
