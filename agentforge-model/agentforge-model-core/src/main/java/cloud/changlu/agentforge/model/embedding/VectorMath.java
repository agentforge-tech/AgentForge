package cloud.changlu.agentforge.model.embedding;

import java.util.List;

/**
 * Small vector helpers shared by knowledge-base retrieval code.
 *
 * <p>Cosine similarity is implemented here so retrieval layers do not depend on a vector DB SDK for
 * local re-ranking or fallback scoring.
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class VectorMath {

    private VectorMath() {}

    /**
     * Computes cosine similarity between two equal-length vectors.
     *
     * @param left first vector
     * @param right second vector
     * @return cosine similarity in [-1, 1], or 0 when invalid
     */
    public static double cosineSimilarity(List<Float> left, List<Float> right) {
        if (left == null || right == null || left.isEmpty() || right.isEmpty()) {
            return 0D;
        }
        int size = Math.min(left.size(), right.size());
        double dot = 0D;
        double normLeft = 0D;
        double normRight = 0D;
        for (int i = 0; i < size; i++) {
            Float l = left.get(i);
            Float r = right.get(i);
            double lv = l == null ? 0D : l.doubleValue();
            double rv = r == null ? 0D : r.doubleValue();
            dot += lv * rv;
            normLeft += lv * lv;
            normRight += rv * rv;
        }
        if (normLeft <= 0D || normRight <= 0D) {
            return 0D;
        }
        double value = dot / (Math.sqrt(normLeft) * Math.sqrt(normRight));
        return Math.max(-1D, Math.min(1D, value));
    }
}
