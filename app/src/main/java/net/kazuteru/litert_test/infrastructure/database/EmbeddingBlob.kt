package net.kazuteru.litert_test.infrastructure.database

import net.kazuteru.litert_test.domain.embedding.Embedding
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** ベクトルと、SQLiteのBLOB列に保存するバイト列との変換（1つの数値につき4バイト）。 */
object EmbeddingBlob {

    /** ベクトルをバイト列にする。 */
    fun encode(embedding: Embedding): ByteArray {
        val values = embedding.toFloatArray()
        val buffer = ByteBuffer.allocate(values.size * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        buffer.asFloatBuffer().put(values)
        return buffer.array()
    }

    /** [encode] で作ったバイト列を、元のベクトルに戻す。 */
    fun decode(bytes: ByteArray): Embedding {
        val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return Embedding(FloatArray(floats.remaining()).also { floats.get(it) })
    }
}
