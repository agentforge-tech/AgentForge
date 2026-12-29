package cloud.changlu.agentforge.model.embedding.batching;

import cloud.changlu.agentforge.model.embedding.EmbeddingModel;
import cloud.changlu.agentforge.model.embedding.request.EmbeddingRequest;
import cloud.changlu.agentforge.model.embedding.response.EmbeddingResponse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Batching decorator that splits large embedding requests into fixed-size batches.
 *
 * <p>Most embedding providers limit how many input segments can be sent in a single request (e.g.
 * 10 / 16 / 2048). The decorator keeps request semantics intact while re-batching upstream calls,
 * preserving input order and merging token usage.
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class BatchingEmbeddingModel implements EmbeddingModel {

    /** Default maximum segments per batch. */
    public static final int DEFAULT_BATCH_SIZE = 10;

    private final EmbeddingModel delegate;
    private final int batchSize;

    public BatchingEmbeddingModel(EmbeddingModel delegate) {
        this(delegate, DEFAULT_BATCH_SIZE);
    }

    public BatchingEmbeddingModel(EmbeddingModel delegate, int batchSize) {
        if (delegate == null) {
            throw new IllegalArgumentException("delegate must not be null");
        }
        this.delegate = delegate;
        this.batchSize = batchSize <= 0 ? DEFAULT_BATCH_SIZE : batchSize;
    }

    public int getBatchSize() {
        return batchSize;
    }

    @Override
    public EmbeddingResponse embed(EmbeddingRequest request) {
        if (request == null || request.getTexts() == null || request.getTexts().isEmpty()) {
            return EmbeddingResponse.builder()
                    .vectors(Collections.<List<Float>>emptyList())
                    .build();
        }
        List<String> texts = request.getTexts();
        if (texts.size() <= batchSize) {
            return delegate.embed(request);
        }
        List<List<Float>> merged = new ArrayList<List<Float>>();
        int totalTokens = 0;
        boolean hasTokenUsage = false;
        for (int start = 0; start < texts.size(); start += batchSize) {
            int end = Math.min(start + batchSize, texts.size());
            List<String> batch = new ArrayList<String>(texts.subList(start, end));
            EmbeddingRequest batchRequest =
                    EmbeddingRequest.builder()
                            .texts(batch)
                            .modelName(request.getModelName())
                            .dimensions(request.getDimensions())
                            .build();
            EmbeddingResponse batchResponse = delegate.embed(batchRequest);
            if (batchResponse == null || batchResponse.getVectors() == null) {
                continue;
            }
            merged.addAll(batchResponse.getVectors());
            if (batchResponse.getInputTokens() != null) {
                hasTokenUsage = true;
                totalTokens += batchResponse.getInputTokens().intValue();
            }
        }
        return EmbeddingResponse.builder()
                .vectors(merged)
                .inputTokens(hasTokenUsage ? Integer.valueOf(totalTokens) : null)
                .build();
    }
}
