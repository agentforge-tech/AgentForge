package cloud.changlu.agentforge.model.embedding.response;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Provider-neutral embedding response.
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class EmbeddingResponse {

    /** Vectors aligned with request texts, each vector is a float list. */
    private final List<List<Float>> vectors;

    /** Token usage reported by the provider, may be null. */
    private final Integer inputTokens;

    private EmbeddingResponse(Builder builder) {
        List<List<Float>> copy = new ArrayList<List<Float>>();
        if (builder.vectors != null) {
            for (List<Float> vector : builder.vectors) {
                copy.add(
                        vector == null
                                ? Collections.<Float>emptyList()
                                : Collections.unmodifiableList(new ArrayList<Float>(vector)));
            }
        }
        this.vectors = Collections.unmodifiableList(copy);
        this.inputTokens = builder.inputTokens;
    }

    public static Builder builder() {
        return new Builder();
    }

    public List<List<Float>> getVectors() {
        return vectors;
    }

    public Integer getInputTokens() {
        return inputTokens;
    }

    /**
     * Dimension of the first vector, or 0 when no vector is present.
     *
     * @return dimension
     */
    public int dimension() {
        if (vectors.isEmpty() || vectors.get(0) == null) {
            return 0;
        }
        return vectors.get(0).size();
    }

    public static final class Builder {
        private List<List<Float>> vectors;
        private Integer inputTokens;

        private Builder() {}

        public Builder vectors(List<List<Float>> vectors) {
            this.vectors = vectors;
            return this;
        }

        public Builder inputTokens(Integer inputTokens) {
            this.inputTokens = inputTokens;
            return this;
        }

        public EmbeddingResponse build() {
            return new EmbeddingResponse(this);
        }
    }
}
