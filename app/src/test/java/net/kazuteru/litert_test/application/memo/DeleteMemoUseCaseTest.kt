package net.kazuteru.litert_test.application.memo

import kotlinx.coroutines.test.runTest
import net.kazuteru.litert_test.application.FakeMemoStore
import net.kazuteru.litert_test.domain.embedding.Embedding
import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId
import net.kazuteru.litert_test.domain.memo.MemoId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [DeleteMemoUseCase] のテスト。 */
class DeleteMemoUseCaseTest {

    private val store = FakeMemoStore().apply { seed("apple", "banana") }
    private val deleteMemo = DeleteMemoUseCase(store)

    @Test
    fun deletesMemoAndItsEmbedding() = runTest {
        store.saveAll(EmbeddingModelId("m"), mapOf(MemoId(1) to Embedding(floatArrayOf(1f))))

        deleteMemo(MemoId(1))

        assertEquals(listOf("banana"), store.findAll().map { it.content.value })
        assertTrue(store.embeddings.isEmpty())
    }

    @Test
    fun deletingMissingMemoDoesNothing() = runTest {
        deleteMemo(MemoId(99))
        assertEquals(2, store.findAll().size)
    }
}
