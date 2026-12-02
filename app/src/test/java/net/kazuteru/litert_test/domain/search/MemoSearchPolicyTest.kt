package net.kazuteru.litert_test.domain.search

import net.kazuteru.litert_test.domain.embedding.Embedding
import net.kazuteru.litert_test.domain.memo.Memo
import net.kazuteru.litert_test.domain.memo.MemoContent
import net.kazuteru.litert_test.domain.memo.MemoId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

/** [MemoSearchPolicy] の、検索結果の絞り込みと並べ方のテスト。 */
class MemoSearchPolicyTest {

    private fun memo(id: Long, content: String) = Memo(MemoId(id), MemoContent.of(content)!!, 0L)

    private fun query(text: String) = SearchQuery.of(text)!!

    /** (1, 0) とのコサイン類似度がちょうど [similarity] になる、長さ1の2次元ベクトルを作る。 */
    private fun vectorWithSimilarity(similarity: Float): Embedding {
        val angle = acos(similarity.toDouble())
        return Embedding(floatArrayOf(cos(angle).toFloat(), sin(angle).toFloat()))
    }

    // 検索語のベクトルの代わりに使う
    private val queryEmbedding = Embedding(floatArrayOf(1f, 0f))

    @Test
    fun rank_keepsSimilarMemosMostSimilarFirst() {
        val memos = listOf(memo(1, "a"), memo(2, "b"), memo(3, "c"))
        val embeddings = mapOf(
            MemoId(1) to vectorWithSimilarity(MemoSearchPolicy.MIN_SIMILARITY + 0.01f),
            MemoId(2) to vectorWithSimilarity(0.95f),
            MemoId(3) to vectorWithSimilarity(MemoSearchPolicy.MIN_SIMILARITY - 0.01f),
        )
        val hits = MemoSearchPolicy.rank(query("fruit"), queryEmbedding, memos, embeddings)
        assertEquals(listOf(2L, 1L), hits.map { it.memo.id.value })
        assertEquals(0.95f, hits[0].similarity!!, 1e-4f)
    }

    @Test
    fun rank_keepsMemosContainingQueryEvenIfDissimilar() {
        val memos = listOf(memo(1, "Buy APPLES"), memo(2, "meeting"))
        val embeddings = mapOf(
            MemoId(1) to vectorWithSimilarity(0f),
            MemoId(2) to vectorWithSimilarity(0f),
        )
        val hits = MemoSearchPolicy.rank(query("apple"), queryEmbedding, memos, embeddings)
        assertEquals(listOf(1L), hits.map { it.memo.id.value })
    }

    @Test
    fun rank_putsMemosWithoutEmbeddingLast() {
        val memos = listOf(memo(1, "apple pie"), memo(2, "apple juice"))
        val embeddings = mapOf(MemoId(2) to vectorWithSimilarity(0.2f))
        val hits = MemoSearchPolicy.rank(query("apple"), queryEmbedding, memos, embeddings)
        assertEquals(listOf(2L, 1L), hits.map { it.memo.id.value })
        assertNull(hits[1].similarity)
    }

    @Test
    fun score_listsEveryMemoMostSimilarFirst() {
        val memos = listOf(memo(1, "a"), memo(2, "b"), memo(3, "c"))
        val embeddings = mapOf(
            MemoId(1) to vectorWithSimilarity(0.1f),
            MemoId(2) to vectorWithSimilarity(0.9f),
        )
        val scored = MemoSearchPolicy.score(queryEmbedding, memos, embeddings)
        assertEquals(listOf(2L, 1L, 3L), scored.map { it.memo.id.value })
    }

    @Test
    fun pickedOrMatching_keepsPickedAndMatchingMemosInOriginalOrder() {
        val memos = listOf(memo(3, "apple juice"), memo(2, "meeting"), memo(1, "banana"))
        // LLMは banana だけを選んだが、検索語をそのまま含む apple juice も結果に入る
        val hits = MemoSearchPolicy.pickedOrMatching(query("apple"), memos, picked = listOf(memo(1, "banana")))
        assertEquals(listOf(3L, 1L), hits.map { it.memo.id.value })
        assertEquals(listOf(null, null), hits.map { it.similarity })
    }

    @Test
    fun keywordMatches_keepsOriginalOrder() {
        val memos = listOf(memo(3, "apple juice"), memo(2, "meeting"), memo(1, "Apple pie"))
        val hits = MemoSearchPolicy.keywordMatches(query("apple"), memos)
        assertEquals(listOf(3L, 1L), hits.map { it.memo.id.value })
        assertNull(hits[0].similarity)
    }
}
