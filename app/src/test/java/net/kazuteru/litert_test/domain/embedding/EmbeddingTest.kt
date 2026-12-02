package net.kazuteru.litert_test.domain.embedding

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** [Embedding] の、コサイン類似度の計算と値としての比較のテスト。 */
class EmbeddingTest {

    private fun embedding(vararg values: Float) = Embedding(values)

    @Test
    fun similarity_ofSameDirectionIsOne() {
        assertEquals(1f, embedding(1f, 2f).similarityTo(embedding(2f, 4f)), 1e-6f)
    }

    @Test
    fun similarity_ofOrthogonalIsZero() {
        assertEquals(0f, embedding(1f, 0f).similarityTo(embedding(0f, 3f)), 1e-6f)
    }

    @Test
    fun similarity_ofOppositeIsMinusOne() {
        assertEquals(-1f, embedding(1f, 1f).similarityTo(embedding(-1f, -1f)), 1e-6f)
    }

    @Test
    fun similarity_isZeroForZeroVectorOrSizeMismatch() {
        assertEquals(0f, embedding(0f, 0f).similarityTo(embedding(1f, 1f)), 0f)
        assertEquals(0f, embedding(1f).similarityTo(embedding(1f, 1f)), 0f)
    }

    @Test
    fun equality_comparesValues() {
        assertEquals(embedding(1f, 2f), embedding(1f, 2f))
        assertNotEquals(embedding(1f, 2f), embedding(2f, 1f))
    }

    @Test
    fun toFloatArray_returnsCopy() {
        val embedding = embedding(1f, 2f)
        embedding.toFloatArray()[0] = 9f
        assertArrayEquals(floatArrayOf(1f, 2f), embedding.toFloatArray(), 0f)
    }
}
