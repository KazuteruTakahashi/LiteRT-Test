package net.kazuteru.litert_test.domain.embedding

import kotlin.math.sqrt

/**
 * 埋め込みベクトル（値オブジェクト）。文章の意味を表す数値の並びで、意味が近い文章ほど向きが近くなる。
 *
 * 渡した配列はそのまま中で使うので、渡した後に書き換えないこと。
 */
class Embedding(private val values: FloatArray) {

    /** ベクトルの次元数（数値の個数）。 */
    val dimension: Int get() = values.size

    /** ベクトルの数値のコピーを返す。 */
    fun toFloatArray(): FloatArray = values.copyOf()

    /**
     * [other] とのコサイン類似度（向きの近さ）を返す。-1〜1の値で、1に近いほど意味が似ている。
     * どちらかのベクトルがすべて0のときや、次元数が違うときは0を返す。
     */
    fun similarityTo(other: Embedding): Float {
        val a = values
        val b = other.values
        if (a.size != b.size) return 0f
        // 内積と、それぞれのベクトルの長さ（の2乗）を同時に求める
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        if (normA == 0.0 || normB == 0.0) return 0f
        return (dot / (sqrt(normA) * sqrt(normB))).toFloat()
    }

    override fun equals(other: Any?): Boolean =
        other is Embedding && values.contentEquals(other.values)

    override fun hashCode(): Int = values.contentHashCode()
}
