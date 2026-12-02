package net.kazuteru.litert_test.domain.memo

/**
 * メモの保存場所の約束。
 * 実際にどこへどう保存するか（SQLiteなど）はインフラ層が決める。
 */
interface MemoRepository {

    /** メモを追加して、振られたIDを返す。作成日時は保存した時刻になる。 */
    suspend fun add(content: MemoContent): MemoId

    /** すべてのメモを、新しい順に返す。 */
    suspend fun findAll(): List<Memo>

    /** IDが [id] のメモを削除する（そのメモのベクトルも一緒に消える）。無ければ何もしない。 */
    suspend fun delete(id: MemoId)
}
