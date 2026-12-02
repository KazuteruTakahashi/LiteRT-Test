package net.kazuteru.litert_test.domain.search

import net.kazuteru.litert_test.domain.memo.Memo

/**
 * 検索で見つかったメモ。
 *
 * @property similarity 検索語との類似度。ベクトルで比べていないとき（部分一致で見つけたときなど）は null。
 */
data class SearchHit(
    val memo: Memo,
    val similarity: Float?,
)
