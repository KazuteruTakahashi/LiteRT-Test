package net.kazuteru.litert_test.infrastructure.database

import net.kazuteru.litert_test.domain.embedding.Embedding
import org.junit.Assert.assertEquals
import org.junit.Test

/** [EmbeddingBlob] の、ベクトルとバイト列の変換のテスト。 */
class EmbeddingBlobTest {

    @Test
    fun roundTrip_keepsValues() {
        val embedding = Embedding(floatArrayOf(0f, 1.5f, -2.25f, Float.MIN_VALUE, 1e10f))
        assertEquals(embedding, EmbeddingBlob.decode(EmbeddingBlob.encode(embedding)))
    }

    @Test
    fun encode_usesFourBytesPerValue() {
        assertEquals(12, EmbeddingBlob.encode(Embedding(FloatArray(3))).size)
    }
}
