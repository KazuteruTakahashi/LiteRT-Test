package net.kazuteru.litert_test.application.search

import kotlinx.coroutines.test.runTest
import net.kazuteru.litert_test.application.FakeEmbedder
import net.kazuteru.litert_test.application.FakeMemoPicker
import net.kazuteru.litert_test.application.FakeMemoStore
import net.kazuteru.litert_test.application.embedding.MemoIndexer
import net.kazuteru.litert_test.application.model.LoadedModel
import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId
import net.kazuteru.litert_test.domain.search.SearchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [SearchMemosUseCase] の、意味検索・LLM検索・部分一致の切り替えのテスト。 */
class SearchMemosUseCaseTest {

    private val modelId = EmbeddingModelId("fake")
    private val embeddingModel = LoadedModel.Embedding(modelId)

    // 「果物」に近い向きのベクトルと、まったく違う向きのベクトルを返す
    private val vectors = mapOf(
        "fruit" to floatArrayOf(1f, 0f),
        "apple pie" to floatArrayOf(0.9f, 0.1f),
        "banana" to floatArrayOf(0.8f, 0.2f),
        "team meeting" to floatArrayOf(0f, 1f),
    )

    private val store = FakeMemoStore().apply { seed("apple pie", "team meeting", "banana") }
    private val embedder = FakeEmbedder(modelId) { vectors.getValue(it) }
    // LLMの偽物は、「果物」の問いかけに apple pie と banana を選ぶ
    private val picker = FakeMemoPicker(pickedTexts = setOf("apple pie", "banana"))
    private val searchMemos = SearchMemosUseCase(store, store, embedder, picker, MemoIndexer(store, embedder))

    private fun query(text: String) = SearchQuery.of(text)!!

    @Test
    fun withoutModel_findsMemosContainingQuery() = runTest {
        val result = searchMemos(query("APPLE"), model = null)
        assertEquals(SearchMethod.KEYWORD, result.method)
        assertEquals(listOf("apple pie"), result.hits.map { it.memo.content.value })
        assertTrue(embedder.embeddedMemos.isEmpty())
        assertTrue(picker.queries.isEmpty())
    }

    @Test
    fun withModel_findsSimilarMemosMostSimilarFirst() = runTest {
        val result = searchMemos(query("fruit"), embeddingModel)
        assertEquals(SearchMethod.SEMANTIC, result.method)
        assertEquals(listOf("apple pie", "banana"), result.hits.map { it.memo.content.value })
        assertEquals(3, result.scored.size)
        assertNull(result.searchFailure)
    }

    @Test
    fun withModel_embedsPendingMemosFirst() = runTest {
        searchMemos(query("fruit"), embeddingModel)
        assertEquals(setOf("apple pie", "team meeting", "banana"), embedder.embeddedMemos.toSet())
        assertEquals(3, store.embeddings.size)
    }

    @Test
    fun modelUnloadedMeanwhile_fallsBackToKeyword() = runTest {
        embedder.modelId = null
        val result = searchMemos(query("banana"), embeddingModel)
        assertEquals(SearchMethod.KEYWORD, result.method)
        assertEquals(listOf("banana"), result.hits.map { it.memo.content.value })
        assertNull(result.searchFailure)
    }

    @Test
    fun embeddingFailure_fallsBackToKeywordAndReportsIt() = runTest {
        embedder.queryFailure = IllegalStateException("boom")
        val result = searchMemos(query("banana"), embeddingModel)
        assertEquals(SearchMethod.KEYWORD, result.method)
        assertEquals(listOf("banana"), result.hits.map { it.memo.content.value })
        assertNotNull(result.searchFailure)
    }

    @Test
    fun withLlm_returnsPickedMemosNewestFirst() = runTest {
        val result = searchMemos(query("fruit"), LoadedModel.Llm)
        assertEquals(SearchMethod.LLM, result.method)
        // LLMが選んだメモを、一覧と同じ新しい順で返す（類似度は無い）
        assertEquals(listOf("banana", "apple pie"), result.hits.map { it.memo.content.value })
        assertTrue(result.hits.all { it.similarity == null })
        assertEquals(listOf("fruit"), picker.queries)
        // LLMのときはベクトル化しない
        assertTrue(embedder.embeddedMemos.isEmpty())
        assertNull(result.searchFailure)
    }

    @Test
    fun withLlm_alsoIncludesMemosContainingQuery() = runTest {
        // LLMが選ばなくても、検索語をそのまま含むメモは結果に入れる
        val result = searchMemos(query("meeting"), LoadedModel.Llm)
        assertEquals(SearchMethod.LLM, result.method)
        assertEquals(listOf("banana", "team meeting", "apple pie"), result.hits.map { it.memo.content.value })
    }

    @Test
    fun llmUnloadedMeanwhile_fallsBackToKeyword() = runTest {
        picker.loaded = false
        val result = searchMemos(query("banana"), LoadedModel.Llm)
        assertEquals(SearchMethod.KEYWORD, result.method)
        assertEquals(listOf("banana"), result.hits.map { it.memo.content.value })
        assertNull(result.searchFailure)
    }

    @Test
    fun llmFailure_fallsBackToKeywordAndReportsIt() = runTest {
        picker.failure = IllegalStateException("boom")
        val result = searchMemos(query("banana"), LoadedModel.Llm)
        assertEquals(SearchMethod.KEYWORD, result.method)
        assertEquals(listOf("banana"), result.hits.map { it.memo.content.value })
        assertNotNull(result.searchFailure)
    }
}
