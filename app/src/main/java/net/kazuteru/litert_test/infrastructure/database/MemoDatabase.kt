package net.kazuteru.litert_test.infrastructure.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * メモを保存するSQLiteデータベースの、テーブルの定義と作り変え（移行）。
 * 読み書きの処理は [SqliteMemoRepository] にある。
 */
class MemoDatabase(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    // 初めて使うときに、テーブルを作る。列の意味は次のとおり。
    //   _id             メモのID（自動で採番）
    //   content         メモ本文
    //   created_at      作成日時（1970年1月1日からのミリ秒）
    //   embedding       埋め込みベクトル（数値の並びをバイト列にしたもの。未計算なら NULL）
    //   embedding_model ベクトルを計算したモデルのID（未計算なら NULL）
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_MEMOS (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_CONTENT TEXT NOT NULL,
                $COLUMN_CREATED_AT INTEGER NOT NULL,
                $COLUMN_EMBEDDING BLOB,
                $COLUMN_EMBEDDING_MODEL TEXT
            )
            """.trimIndent()
        )
    }

    /** 古いバージョンのデータベースを、今のテーブル構成に作り変える。 */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // バージョン1 → 2: ベクトル用の列を追加する（既存のメモはそのまま残る）
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_MEMOS ADD COLUMN $COLUMN_EMBEDDING BLOB")
            db.execSQL("ALTER TABLE $TABLE_MEMOS ADD COLUMN $COLUMN_EMBEDDING_MODEL TEXT")
        }
    }

    internal companion object {
        const val DATABASE_NAME = "memos.db"
        // テーブル構成を変えたら上げる。上げると onUpgrade が呼ばれる
        const val DATABASE_VERSION = 2
        const val TABLE_MEMOS = "memos"
        const val COLUMN_ID = "_id"
        const val COLUMN_CONTENT = "content"
        const val COLUMN_CREATED_AT = "created_at"
        const val COLUMN_EMBEDDING = "embedding"
        const val COLUMN_EMBEDDING_MODEL = "embedding_model"
    }
}
