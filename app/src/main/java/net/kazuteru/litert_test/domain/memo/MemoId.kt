package net.kazuteru.litert_test.domain.memo

/** メモを見分けるためのID（値オブジェクト）。メモを追加した順に振られる。 */
@JvmInline
value class MemoId(val value: Long)
