package net.kazuteru.litert_test.domain.embedding

import net.kazuteru.litert_test.domain.memo.Memo
import net.kazuteru.litert_test.domain.memo.MemoId

/**
 * メモのベクトルの保存場所の約束。
 * ベクトルは、計算したモデルのIDと組にして保存する（IDが違うベクトルは比べられないため）。
 */
interface MemoEmbeddingRepository {

    /** モデル [modelId] で計算したベクトルをまだ持っていないメモを、古い順に返す。 */
    suspend fun findMemosWithoutEmbedding(modelId: EmbeddingModelId): List<Memo>

    /** モデル [modelId] で計算したベクトルを、メモのIDごとに返す。 */
    suspend fun findEmbeddings(modelId: EmbeddingModelId): Map<MemoId, Embedding>

    /** モデル [modelId] で計算した各メモのベクトルを保存する（そのメモの前のベクトルは上書きする）。 */
    suspend fun saveAll(modelId: EmbeddingModelId, embeddings: Map<MemoId, Embedding>)
}
