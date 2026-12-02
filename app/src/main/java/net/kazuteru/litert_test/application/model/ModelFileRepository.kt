package net.kazuteru.litert_test.application.model

import java.io.File

/**
 * モデルファイルの置き場所の約束。
 * 選ばれたファイルをアプリ専用の領域にコピーし、次回起動時に読み込むファイルを覚えておく。
 */
interface ModelFileRepository {

    /** 前回読み込みに成功したモデルのファイル。覚えていない場合や、ファイルが消えている場合は null。 */
    val savedModel: File?

    /**
     * [source]（ファイル選択画面が返したURIの文字列）のファイルをコピーし、コピーしたファイルを返す。
     * 今までのモデルのファイルはそのまま残す（新しいモデルが使えなかったときに戻れるように）。
     * [onProgress] にはコピーの進み具合（%、分からないときは null）を渡す。
     *
     * @throws UnsupportedModelFileException LiteRT-LMのモデルファイルではなかった場合（何もコピーしない）。
     */
    suspend fun import(source: String, onProgress: (percent: Int?) -> Unit): File

    /**
     * [model] を今のモデルにする。次回起動時に読み込むよう覚え、ほかのモデルのファイルは削除する。
     * 読み込みに成功してから呼ぶこと。
     */
    fun setCurrent(model: File)

    /** [model] を削除し、次回起動時にも読み込まないようにする。 */
    fun forget(model: File)
}

/** 選ばれたファイルが、LiteRT-LMで読めるモデルファイル（.litertlm）ではなかったことを表す。 */
class UnsupportedModelFileException : IllegalArgumentException("Not a .litertlm model")
