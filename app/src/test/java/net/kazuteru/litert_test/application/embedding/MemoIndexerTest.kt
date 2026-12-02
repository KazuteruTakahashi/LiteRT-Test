package net.kazuteru.litert_test.application.embedding

import kotlinx.coroutines.test.runTest
import net.kazuteru.litert_test.application.FakeEmbedder
import net.kazuteru.litert_test.application.FakeMemoStore
import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [MemoIndexer] の、未計算のメモだけをベクトル化する動きと、途中で止まる条件のテスト。 */
class MemoIndexerTest {

    private val modelId = EmbeddingModelId("model-a")
    private val store = FakeMemoStore()
    private val embedder = FakeEmbedder(modelId)
    private val indexer = MemoIndexer(store, embedder)

    @Test
    fun embedsOnlyMemosWithoutEmbedding() = runTest {
        store.seed("one", "two")
        indexer.indexPending(modelId)
        store.seed("three")

        val failure = indexer.indexPending(modelId)

        assertNull(failure)
        assertEquals(listOf("one", "two", "three"), embedder.embeddedMemos)
        assertTrue(store.embeddings.values.all { it.first == modelId })
        assertNull(indexer.progress.value)
    }

    @Test
    fun reembedsMemosFromAnotherModel() = runTest {
        store.seed("one")
        indexer.indexPending(EmbeddingModelId("model-old").also { embedder.modelId = it })
        embedder.modelId = modelId

        indexer.indexPending(modelId)

        assertEquals(modelId, store.embeddings.values.single().first)
    }

    @Test
    fun stopsWhenModelChangedMeanwhile() = runTest {
        store.seed(*Array(10) { "memo $it" })
        // 依頼されたのは model-a だが、実際には別のモデルが読み込まれている
        embedder.modelId = EmbeddingModelId("model-b")

        indexer.indexPending(modelId)

        // 最初のひとまとまり（8件）だけ新しいモデルのIDで保存して止まる
        assertEquals(8, store.embeddings.size)
        assertTrue(store.embeddings.values.all { it.first == EmbeddingModelId("model-b") })
    }

    @Test
    fun stopsWhenModelUnloaded() = runTest {
        store.seed("one")
        embedder.modelId = null

        val failure = indexer.indexPending(modelId)

        assertNull(failure)
        assertTrue(store.embeddings.isEmpty())
    }
}
