package net.kazuteru.litert_test.domain.embedding

import net.kazuteru.litert_test.domain.memo.MemoContent
import net.kazuteru.litert_test.domain.search.SearchQuery

/**
 * 文章を埋め込みベクトルに変える仕組みの約束。実物はインフラ層のモデル（EmbeddingGemma など）。
 * どちらのメソッドも、モデルが読み込まれていないときは null を返す。
 */
interface TextEmbedder {

    /** 検索語 [query] のベクトルを返す。 */
    suspend fun embedQuery(query: SearchQuery): Embedded<Embedding>?

    /** [contents] の各メモ本文のベクトルを、同じ順番で返す。 */
    suspend fun embedMemos(contents: List<MemoContent>): Embedded<List<Embedding>>?
}
