package cloud.changlu.agentforge.model.embedding;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;

/** {@link VectorMath} 余弦相似度计算。 */
public class VectorMathTest {

    @Test
    public void shouldComputeCosineSimilarity() {
        assertEquals(
                1D,
                VectorMath.cosineSimilarity(Arrays.asList(1F, 0F), Arrays.asList(2F, 0F)),
                1e-6);
        assertEquals(
                0D,
                VectorMath.cosineSimilarity(Arrays.asList(1F, 0F), Arrays.asList(0F, 1F)),
                1e-6);
        assertEquals(
                -1D,
                VectorMath.cosineSimilarity(Arrays.asList(1F, 0F), Arrays.asList(-1F, 0F)),
                1e-6);
    }

    @Test
    public void shouldReturnZeroForInvalidInput() {
        assertEquals(0D, VectorMath.cosineSimilarity(null, Arrays.asList(1F)), 1e-6);
        assertEquals(
                0D,
                VectorMath.cosineSimilarity(Arrays.asList(0F, 0F), Arrays.asList(1F, 1F)),
                1e-6);
    }
}
