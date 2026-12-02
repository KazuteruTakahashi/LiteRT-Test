package net.kazuteru.litert_test.domain.search

import net.kazuteru.litert_test.domain.memo.Memo

/**
 * メモの一覧を読んで、検索語に関連するメモを選ぶ仕組みの約束。実物はインフラ層のLLM（Gemma3 など）。
 * ベクトルの類似度ではなく、文章を読んだ判断で選ぶので、類似度の値は付かない。
 */
interface MemoPicker {

    /**
     * [memos] の中から、検索語 [query] に関連するメモを選んで返す（[memos] の順番のまま）。
     * モデルが読み込まれていないときは null を返す。
     */
    suspend fun pick(query: SearchQuery, memos: List<Memo>): List<Memo>?
}
