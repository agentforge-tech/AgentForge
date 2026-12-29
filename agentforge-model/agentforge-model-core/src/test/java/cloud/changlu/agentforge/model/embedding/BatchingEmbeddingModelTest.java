package cloud.changlu.agentforge.model.embedding;

import cloud.changlu.agentforge.model.embedding.batching.BatchingEmbeddingModel;
import cloud.changlu.agentforge.model.embedding.request.EmbeddingRequest;
import cloud.changlu.agentforge.model.embedding.response.EmbeddingResponse;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** {@link BatchingEmbeddingModel} 分批与顺序保持行为。 */
public class BatchingEmbeddingModelTest {

    private static EmbeddingModel fakeModel(final List<Integer> batchSizes) {
        return new EmbeddingModel() {
            @Override
            public EmbeddingResponse embed(EmbeddingRequest request) {
                batchSizes.add(request.getTexts().size());
                List<List<Float>> vectors = new ArrayList<List<Float>>();
                for (String text : request.getTexts()) {
                    vectors.add(Arrays.asList(Float.valueOf(text.length())));
                }
                return EmbeddingResponse.builder()
                        .vectors(vectors)
                        .inputTokens(request.getTexts().size())
                        .build();
            }
        };
    }

    @Test
    public void shouldSplitIntoBatchesAndKeepOrder() {
        List<Integer> sizes = new ArrayList<Integer>();
        BatchingEmbeddingModel model = new BatchingEmbeddingModel(fakeModel(sizes), 2);
        EmbeddingResponse response =
                model.embed(
                        EmbeddingRequest.builder()
                                .texts(Arrays.asList("a", "bb", "ccc", "dddd", "eeeee"))
                                .build());
        assertEquals(Arrays.asList(2, 2, 1), sizes);
        assertEquals(5, response.getVectors().size());
        assertEquals(Float.valueOf(1F), response.getVectors().get(0).get(0));
        assertEquals(Float.valueOf(3F), response.getVectors().get(2).get(0));
        assertEquals(Float.valueOf(5F), response.getVectors().get(4).get(0));
        assertEquals(Integer.valueOf(5), response.getInputTokens());
    }

    @Test
    public void shouldPassThroughWhenWithinBatchSize() {
        List<Integer> sizes = new ArrayList<Integer>();
        BatchingEmbeddingModel model = new BatchingEmbeddingModel(fakeModel(sizes), 10);
        EmbeddingResponse response =
                model.embed(EmbeddingRequest.builder().texts(Arrays.asList("a", "b")).build());
        assertEquals(1, sizes.size());
        assertEquals(2, response.getVectors().size());
    }

    @Test
    public void shouldHandleEmptyRequest() {
        BatchingEmbeddingModel model =
                new BatchingEmbeddingModel(fakeModel(new ArrayList<Integer>()), 2);
        EmbeddingResponse response =
                model.embed(
                        EmbeddingRequest.builder()
                                .texts(java.util.Collections.<String>emptyList())
                                .build());
        assertTrue(response.getVectors().isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void shouldRejectNullDelegate() {
        new BatchingEmbeddingModel(null, 5);
    }
}
