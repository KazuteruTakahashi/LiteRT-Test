package net.kazuteru.litert_test.application.memo

import net.kazuteru.litert_test.domain.memo.MemoContent
import net.kazuteru.litert_test.domain.memo.MemoRepository

/** メモを追加する。 */
class AddMemoUseCase(private val memoRepository: MemoRepository) {

    /** [text] をメモとして保存する。空白しか無いときは何もせず false を返す。 */
    suspend operator fun invoke(text: String): Boolean {
        val content = MemoContent.of(text) ?: return false
        memoRepository.add(content)
        return true
    }
}
