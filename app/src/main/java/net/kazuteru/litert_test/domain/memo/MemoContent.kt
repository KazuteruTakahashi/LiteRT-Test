package net.kazuteru.litert_test.domain.memo

/**
 * メモの本文（値オブジェクト）。前後の空白は取り除き、空のメモは作れない。
 * 作るときは [of] を使う。
 */
@JvmInline
value class MemoContent private constructor(val value: String) {

    /** 本文に [text] がそのまま含まれているかを返す（大文字と小文字は区別しない）。 */
    fun contains(text: String): Boolean = value.contains(text, ignoreCase = true)

    companion object {
        /** [raw] からメモの本文を作る。空白しか無いときは null を返す。 */
        fun of(raw: String): MemoContent? =
            raw.trim().takeIf { it.isNotEmpty() }?.let(::MemoContent)
    }
}
