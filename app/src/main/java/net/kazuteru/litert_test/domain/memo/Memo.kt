package net.kazuteru.litert_test.domain.memo

/**
 * 1件のメモ（エンティティ）。
 *
 * @property id メモのID
 * @property content メモの本文
 * @property createdAt 作成日時（1970年1月1日からのミリ秒）
 */
data class Memo(
    val id: MemoId,
    val content: MemoContent,
    val createdAt: Long,
)
