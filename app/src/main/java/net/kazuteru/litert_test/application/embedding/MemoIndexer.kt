package net.kazuteru.litert_test.application.embedding

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId
import net.kazuteru.litert_test.domain.embedding.MemoEmbeddingRepository
import net.kazuteru.litert_test.domain.embedding.TextEmbedder

/** ベクトル化の進み具合。[total] 件のうち [done] 件が終わった。 */
data class IndexProgress(val done: Int, val total: Int)

/**
 * まだベクトルを持っていないメモをベクトル化して保存する（このアプリでは「インデックス作成」と呼ぶ）。
 * 処理が2つ同時に走って同じメモを二重に計算しないよう、一度に1つずつ実行する。
 */
class MemoIndexer(
    private val embeddingRepository: MemoEmbeddingRepository,
    private val embedder: TextEmbedder,
) {
    private val mutex = Mutex()

    private val _progress = MutableStateFlow<IndexProgress?>(null)

    /** ベクトル化している間だけ、その進み具合が入る。それ以外のときは null。 */
    val progress: StateFlow<IndexProgress?> = _progress.asStateFlow()

    /**
     * モデル [modelId] のベクトルをまだ持っていないメモを、すべてベクトル化して保存する。
     * 途中で別のモデルに替わったり、モデルがアンロードされたりしたら、そこで止める
     * （新しいモデル用のベクトル化は、そのモデルを読み込んだ後にあらためて行われる）。
     *
     * @return 失敗したときはその例外。成功（または途中で止めた）ときは null。
     */
    suspend fun indexPending(modelId: EmbeddingModelId): Exception? = mutex.withLock {
        try {
            // 処理の途中で追加されたメモも拾えるよう、未計算のメモが無くなるまで繰り返す
            while (true) {
                val pending = embeddingRepository.findMemosWithoutEmbedding(modelId)
                if (pending.isEmpty()) break
                // 決まった件数ずつ、まとめて計算する（そのたびに進み具合も更新する）
                for ((index, batch) in pending.chunked(BATCH_SIZE).withIndex()) {
                    _progress.value = IndexProgress(index * BATCH_SIZE, pending.size)
                    val embedded = embedder.embedMemos(batch.map { it.content })
                        ?: return@withLock null // 途中でモデルがアンロードされた
                    // 件数が合わないと、保存されなかったメモをいつまでも計算し直すことになるので止める
                    check(embedded.value.size == batch.size) {
                        "Got ${embedded.value.size} embeddings for ${batch.size} memos"
                    }
                    embeddingRepository.saveAll(
                        embedded.modelId,
                        batch.map { it.id }.zip(embedded.value).toMap(),
                    )
                    // 計算している間に別のモデルに替わっていたら、ここで止める
                    if (embedded.modelId != modelId) return@withLock null
                }
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e
        } finally {
            // 成功しても失敗しても、進み具合の表示は消す
            _progress.value = null
        }
    }

    private companion object {
        // 一度にまとめてベクトル化するメモの件数
        const val BATCH_SIZE = 8
    }
}
