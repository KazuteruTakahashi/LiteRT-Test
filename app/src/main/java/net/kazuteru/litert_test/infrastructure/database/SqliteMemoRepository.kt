package net.kazuteru.litert_test.infrastructure.database

import android.content.ContentValues
import android.database.Cursor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.kazuteru.litert_test.domain.embedding.Embedding
import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId
import net.kazuteru.litert_test.domain.embedding.MemoEmbeddingRepository
import net.kazuteru.litert_test.domain.memo.Memo
import net.kazuteru.litert_test.domain.memo.MemoContent
import net.kazuteru.litert_test.domain.memo.MemoId
import net.kazuteru.litert_test.domain.memo.MemoRepository
import net.kazuteru.litert_test.infrastructure.database.MemoDatabase.Companion.COLUMN_CONTENT
import net.kazuteru.litert_test.infrastructure.database.MemoDatabase.Companion.COLUMN_CREATED_AT
import net.kazuteru.litert_test.infrastructure.database.MemoDatabase.Companion.COLUMN_EMBEDDING
import net.kazuteru.litert_test.infrastructure.database.MemoDatabase.Companion.COLUMN_EMBEDDING_MODEL
import net.kazuteru.litert_test.infrastructure.database.MemoDatabase.Companion.COLUMN_ID
import net.kazuteru.litert_test.infrastructure.database.MemoDatabase.Companion.TABLE_MEMOS

/**
 * メモとそのベクトルを、SQLiteデータベース [database] に読み書きする。
 * ファイルの読み書きは待ち時間があるので、どの処理もIO用のスレッドで行う。
 */
class SqliteMemoRepository(private val database: MemoDatabase) :
    MemoRepository, MemoEmbeddingRepository {

    override suspend fun add(content: MemoContent): MemoId = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(COLUMN_CONTENT, content.value)
            put(COLUMN_CREATED_AT, System.currentTimeMillis())
        }
        MemoId(database.writableDatabase.insertOrThrow(TABLE_MEMOS, null, values))
    }

    override suspend fun findAll(): List<Memo> = withContext(Dispatchers.IO) {
        database.readableDatabase.query(
            TABLE_MEMOS, MEMO_COLUMNS, null, null, null, null, "$COLUMN_ID DESC",
        ).use { it.toMemos() }
    }

    override suspend fun delete(id: MemoId) {
        withContext(Dispatchers.IO) {
            database.writableDatabase.delete(TABLE_MEMOS, "$COLUMN_ID = ?", arrayOf(id.value.toString()))
        }
    }

    override suspend fun findMemosWithoutEmbedding(modelId: EmbeddingModelId): List<Memo> =
        withContext(Dispatchers.IO) {
            database.readableDatabase.query(
                TABLE_MEMOS,
                MEMO_COLUMNS,
                "$COLUMN_EMBEDDING_MODEL IS NULL OR $COLUMN_EMBEDDING_MODEL != ?",
                arrayOf(modelId.value),
                null, null,
                "$COLUMN_ID ASC",
            ).use { it.toMemos() }
        }

    override suspend fun findEmbeddings(modelId: EmbeddingModelId): Map<MemoId, Embedding> =
        withContext(Dispatchers.IO) {
            database.readableDatabase.query(
                TABLE_MEMOS,
                arrayOf(COLUMN_ID, COLUMN_EMBEDDING),
                "$COLUMN_EMBEDDING_MODEL = ?",
                arrayOf(modelId.value),
                null, null, null,
            ).use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) {
                        put(MemoId(cursor.getLong(0)), EmbeddingBlob.decode(cursor.getBlob(1)))
                    }
                }
            }
        }

    override suspend fun saveAll(modelId: EmbeddingModelId, embeddings: Map<MemoId, Embedding>) {
        withContext(Dispatchers.IO) {
            val db = database.writableDatabase
            // まとめて1回で書き込む（途中で失敗したら、どれも保存しない）
            db.beginTransaction()
            try {
                for ((memoId, embedding) in embeddings) {
                    val values = ContentValues().apply {
                        put(COLUMN_EMBEDDING, EmbeddingBlob.encode(embedding))
                        put(COLUMN_EMBEDDING_MODEL, modelId.value)
                    }
                    db.update(TABLE_MEMOS, values, "$COLUMN_ID = ?", arrayOf(memoId.value.toString()))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    /** 検索結果の各行を [Memo] にする（列は [MEMO_COLUMNS] の順に並んでいる前提）。 */
    private fun Cursor.toMemos(): List<Memo> = buildList {
        while (moveToNext()) {
            // 保存するときに空のメモは弾いているので、ここで null になることはない
            val content = checkNotNull(MemoContent.of(getString(1))) { "Empty memo in database" }
            add(Memo(MemoId(getLong(0)), content, getLong(2)))
        }
    }

    private companion object {
        // メモを読み出すときの列（ベクトルは大きいので、必要なときだけ別に読む）
        val MEMO_COLUMNS = arrayOf(COLUMN_ID, COLUMN_CONTENT, COLUMN_CREATED_AT)
    }
}
