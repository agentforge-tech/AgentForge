package cloud.changlu.agentforge.model.embedding;

import cloud.changlu.agentforge.model.embedding.request.EmbeddingRequest;
import cloud.changlu.agentforge.model.embedding.response.EmbeddingResponse;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Provider-neutral embedding model abstraction.
 *
 * <p>Embedding turns text (or a list of texts) into dense float vectors. It is the vector-side
 * counterpart of {@code ChatModel}: provider adapters implement this interface while upper layers
 * (knowledge base, retrieval) depend only on this contract.
 *
 * @author changlu
 * @since 2026-12-27
 */
public interface EmbeddingModel {

    /**
     * Embeds a single text and returns its vector response.
     *
     * @param request embedding request
     * @return embedding response containing at least one embedding
     */
    EmbeddingResponse embed(EmbeddingRequest request);

    /**
     * Convenience method: embeds a single text and returns its float vector.
     *
     * @param text text to embed
     * @return vector
     */
    default List<Float> embed(String text) {
        Objects.requireNonNull(text, "text");
        EmbeddingResponse response =
                embed(EmbeddingRequest.builder().texts(Arrays.asList(text)).build());
        if (response == null || response.getVectors() == null || response.getVectors().isEmpty()) {
            throw new IllegalStateException("Embedding model returned no vector");
        }
        return response.getVectors().get(0);
    }

    /**
     * Convenience method: embeds a batch of texts and returns vectors in the same order.
     *
     * @param texts texts to embed
     * @return vectors
     */
    default List<List<Float>> embedAll(List<String> texts) {
        Objects.requireNonNull(texts, "texts");
        EmbeddingResponse response = embed(EmbeddingRequest.builder().texts(texts).build());
        if (response == null || response.getVectors() == null) {
            return java.util.Collections.emptyList();
        }
        return response.getVectors();
    }
}
