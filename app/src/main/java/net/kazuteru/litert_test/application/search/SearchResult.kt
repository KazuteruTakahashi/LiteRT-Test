package net.kazuteru.litert_test.application.search

import net.kazuteru.litert_test.domain.search.SearchHit

/** 実際に使った検索のしかた。 */
enum class SearchMethod {
    /** 意味検索（埋め込みモデル）。ベクトルの類似度が高い順に並んでいる。 */
    SEMANTIC,

    /** LLM検索。LLMがメモの一覧を読んで関連すると答えたメモを、新しい順に並べている。 */
    LLM,

    /** 部分一致。検索語をそのまま含むメモを、新しい順に並べている。 */
    KEYWORD,
}

/**
 * メモの検索結果。
 *
 * @property hits 見つかったメモ
 * @property method 実際に使った検索のしかた
 * @property scored 全メモの類似度（高い順）。しきい値を調整するときのログ用で、意味検索のときだけ入る
 * @property indexFailure 検索の前に行うベクトル化に失敗したときの例外。成功したときは null
 * @property searchFailure 意味検索・LLM検索に失敗して部分一致に切り替えたときの例外。成功したときは null
 */
data class SearchResult(
    val hits: List<SearchHit>,
    val method: SearchMethod,
    val scored: List<SearchHit> = emptyList(),
    val indexFailure: Exception? = null,
    val searchFailure: Exception? = null,
)
