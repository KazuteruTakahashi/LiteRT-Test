package net.kazuteru.litert_test.application.memo

import net.kazuteru.litert_test.domain.memo.MemoId
import net.kazuteru.litert_test.domain.memo.MemoRepository

/** メモを削除する。 */
class DeleteMemoUseCase(private val memoRepository: MemoRepository) {

    /** IDが [id] のメモを削除する。 */
    suspend operator fun invoke(id: MemoId) {
        memoRepository.delete(id)
    }
}
