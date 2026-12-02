package net.kazuteru.litert_test.domain.search

/**
 * 検索語（値オブジェクト）。前後の空白は取り除き、空の検索語は作れない。
 * 作るときは [of] を使う。
 */
@JvmInline
value class SearchQuery private constructor(val value: String) {

    companion object {
        /** [raw] から検索語を作る。空白しか無いときは null を返す。 */
        fun of(raw: String): SearchQuery? =
            raw.trim().takeIf { it.isNotEmpty() }?.let(::SearchQuery)
    }
}
