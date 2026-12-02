package net.kazuteru.litert_test.application.memo

import net.kazuteru.litert_test.domain.memo.Memo
import net.kazuteru.litert_test.domain.memo.MemoRepository

/** すべてのメモを、新しい順に取り出す。 */
class GetMemosUseCase(private val memoRepository: MemoRepository) {

    suspend operator fun invoke(): List<Memo> = memoRepository.findAll()
}
