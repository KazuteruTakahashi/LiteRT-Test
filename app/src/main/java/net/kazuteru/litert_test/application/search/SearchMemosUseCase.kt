package net.kazuteru.litert_test.application.search

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.kazuteru.litert_test.application.embedding.MemoIndexer
import net.kazuteru.litert_test.application.model.LoadedModel
import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId
import net.kazuteru.litert_test.domain.embedding.MemoEmbeddingRepository
import net.kazuteru.litert_test.domain.embedding.TextEmbedder
import net.kazuteru.litert_test.domain.memo.Memo
import net.kazuteru.litert_test.domain.memo.MemoRepository
import net.kazuteru.litert_test.domain.search.MemoPicker
import net.kazuteru.litert_test.domain.search.MemoSearchPolicy
import net.kazuteru.litert_test.domain.search.SearchHit
import net.kazuteru.litert_test.domain.search.SearchQuery

/**
 * 検索語に関連するメモを探す。読み込んでいるモデルの種類で、探し方が変わる。
 * - 埋め込みモデル: 意味検索（ベクトルの類似度）
 * - LLM: LLM検索（メモの一覧を読ませて、関連するものを答えさせる）
 * - モデルが無い: 検索語をそのまま含むメモを探す（部分一致）
 * 意味検索・LLM検索に失敗したときも、部分一致の結果に切り替える。
 */
class SearchMemosUseCase(
    private val memoRepository: MemoRepository,
    private val embeddingRepository: MemoEmbeddingRepository,
    private val embedder: TextEmbedder,
    private val picker: MemoPicker,
    private val indexer: MemoIndexer,
) {

    /** [query] に関連するメモを探す。[model] は読み込んでいるモデル（使えるモデルが無ければ null）。 */
    suspend operator fun invoke(query: SearchQuery, model: LoadedModel?): SearchResult {
        val memos = memoRepository.findAll()
        // まず部分一致の結果を用意しておく（モデルで検索できなかったときは、これを返す）
        val keywordHits = MemoSearchPolicy.keywordMatches(query, memos)
        return when (model) {
            null -> SearchResult(keywordHits, SearchMethod.KEYWORD)
            is LoadedModel.Embedding -> searchBySimilarity(query, model.id, memos, keywordHits)
            LoadedModel.Llm -> searchByLlm(query, memos, keywordHits)
        }
    }

    /** 埋め込みモデル [modelId] で、ベクトルの類似度が高いメモを探す。 */
    private suspend fun searchBySimilarity(
        query: SearchQuery,
        modelId: EmbeddingModelId,
        memos: List<Memo>,
        keywordHits: List<SearchHit>,
    ): SearchResult {
        // 前回のベクトル化の後に追加されたメモも見つかるよう、先にベクトル化を済ませる。
        // 失敗しても、ベクトルのあるメモだけで検索を続ける。
        val indexFailure = indexer.indexPending(modelId)
        return try {
            // 途中でモデルがアンロードされると null になる。そのときは部分一致の結果にする
            val queryEmbedding = embedder.embedQuery(query)
                ?: return SearchResult(keywordHits, SearchMethod.KEYWORD, indexFailure = indexFailure)
            // 検索語と同じモデルで計算したベクトルだけを比べる
            val embeddings = embeddingRepository.findEmbeddings(queryEmbedding.modelId)
            withContext(Dispatchers.Default) {
                SearchResult(
                    hits = MemoSearchPolicy.rank(query, queryEmbedding.value, memos, embeddings),
                    method = SearchMethod.SEMANTIC,
                    scored = MemoSearchPolicy.score(queryEmbedding.value, memos, embeddings),
                    indexFailure = indexFailure,
                )
            }
        } catch (e: CancellationException) {
            // 新しい検索などで取り消されたときは、そのまま終わらせる
            throw e
        } catch (e: Exception) {
            SearchResult(keywordHits, SearchMethod.KEYWORD, indexFailure = indexFailure, searchFailure = e)
        }
    }

    /** LLMにメモの一覧を読ませて、関連するメモを選ばせる。 */
    private suspend fun searchByLlm(
        query: SearchQuery,
        memos: List<Memo>,
        keywordHits: List<SearchHit>,
    ): SearchResult =
        try {
            // 途中でモデルがアンロードされると null になる。そのときは部分一致の結果にする
            val picked = picker.pick(query, memos)
                ?: return SearchResult(keywordHits, SearchMethod.KEYWORD)
            SearchResult(MemoSearchPolicy.pickedOrMatching(query, memos, picked), SearchMethod.LLM)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SearchResult(keywordHits, SearchMethod.KEYWORD, searchFailure = e)
        }
}
