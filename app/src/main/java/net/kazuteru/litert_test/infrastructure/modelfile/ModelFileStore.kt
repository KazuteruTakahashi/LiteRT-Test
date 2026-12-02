package net.kazuteru.litert_test.infrastructure.modelfile

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.kazuteru.litert_test.application.model.ModelFileRepository
import net.kazuteru.litert_test.application.model.UnsupportedModelFileException
import net.kazuteru.litert_test.infrastructure.litertlm.LitertLmFile
import java.io.File
import java.io.InputStream

/**
 * ユーザーが選んだモデルファイルを、アプリ専用の領域で管理する。
 *
 * LiteRT-LMはファイルのパスを指定してモデルを開くが、ファイル選択画面で選んだファイルはパスでは
 * 受け取れない（content:// で始まるURIになる）。そのため、選ばれたファイルをアプリ専用の領域に
 * コピーして使う。コピー先のパスは保存しておき、次回起動時に自動で読み込む。
 */
class ModelFileStore(private val context: Context) : ModelFileRepository {

    // モデルファイルのコピー先（アプリ専用の領域）
    private val modelDir = File(context.filesDir, "models")

    // 次回起動時に読み込むモデルのパスを覚えておく場所
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override val savedModel: File?
        get() = prefs.getString(KEY_MODEL_PATH, null)?.let(::File)?.takeIf { it.isFile }

    override suspend fun import(source: String, onProgress: (percent: Int?) -> Unit): File =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(source)
            val resolver = context.contentResolver
            // ファイル名と大きさ（進み具合の計算に使う）を取得する
            val (name, size) = resolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) null
                else cursor.getString(0) to (if (cursor.isNull(1)) -1L else cursor.getLong(1))
            } ?: (null to -1L)

            val input = resolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open $uri")
            input.use {
                // 先頭の数バイトだけ読んで、モデルファイルかどうかを先に確かめる。
                // 違っていれば、大きなファイルでもコピーせずにここで止める。
                val header = ByteArray(LitertLmFile.HEADER_SIZE)
                val headerLength = input.readUpTo(header)
                if (!LitertLmFile.hasMagic(header, headerLength)) {
                    throw UnsupportedModelFileException()
                }
                // ファイル名に / や \ が入っているとフォルダの区切りと解釈されるので、_ に置き換える
                val fileName = LitertLmFile.fileNameFor(
                    name?.replace(Regex("[\\\\/]"), "_")?.ifBlank { null } ?: DEFAULT_NAME
                )

                // 今までのモデルと同じ名前でも上書きしないよう、取り込みごとに別のフォルダへコピーする。
                // ファイル名自体は変えないので、モデルのIDは変わらない（保存済みのベクトルをそのまま使える）
                val importDir = File(modelDir, "$IMPORT_DIR_PREFIX${System.currentTimeMillis()}")
                check(importDir.mkdirs()) { "Cannot create $importDir" }
                // コピーの途中で失敗しても中途半端なファイルが残らないよう、
                // いったん別の名前で書き込み、最後に正式な名前へ変える
                val partial = File(importDir, "$fileName$PARTIAL_SUFFIX")
                try {
                    partial.outputStream().use { output ->
                        // 確認のために読んだ先頭部分を、まず書き込む
                        output.write(header, 0, headerLength)
                        val buffer = ByteArray(BUFFER_SIZE)
                        var copied = headerLength.toLong()
                        var lastPercent = -1
                        onProgress(null)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            // 進み具合は、1%単位で変わったときだけ知らせる
                            if (size > 0) {
                                val percent = (copied * 100 / size).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                            // 処理が取り消されていたら、ここで中断する
                            ensureActive()
                        }
                    }
                    val model = File(importDir, fileName)
                    check(partial.renameTo(model)) { "Cannot rename $partial to $model" }
                    model
                } finally {
                    // 成功していれば名前を変えた後なので何も起きない。失敗時は書きかけのファイルとフォルダを消す
                    partial.delete()
                    importDir.delete()
                }
            }
        }

    override fun setCurrent(model: File) {
        prefs.edit { putString(KEY_MODEL_PATH, model.path) }
        // 今のモデル（とそれが入っているフォルダ）以外は、もう使わないので消して容量を空ける
        modelDir.listFiles()
            ?.filter { it != model && it != model.parentFile }
            ?.forEach { it.deleteRecursively() }
    }

    override fun forget(model: File) {
        model.delete()
        // 取り込みごとに作ったフォルダも、空になったので消す（以前の版では models の直下に置いていた）
        model.parentFile?.takeIf { it != modelDir }?.delete()
        if (prefs.getString(KEY_MODEL_PATH, null) == model.path) {
            prefs.edit { remove(KEY_MODEL_PATH) }
        }
    }

    /** [buffer] がいっぱいになるか、ファイルの終わりに来るまで読み込み、読んだバイト数を返す。 */
    private fun InputStream.readUpTo(buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = read(buffer, total, buffer.size - total)
            if (read < 0) break
            total += read
        }
        return total
    }

    private companion object {
        // 以前のバージョンと同じ保存場所を使い、保存済みの設定を引き継ぐ
        const val PREFS_NAME = "model"
        const val KEY_MODEL_PATH = "model_path"
        // ファイル名が取得できなかったときの名前（拡張子は後で付く）
        const val DEFAULT_NAME = "model"
        // 取り込みごとに作るフォルダの名前の頭
        const val IMPORT_DIR_PREFIX = "import-"
        // コピー中のファイルに付ける拡張子
        const val PARTIAL_SUFFIX = ".partial"
        // コピーのとき、一度に読み書きするバイト数（1MB）
        const val BUFFER_SIZE = 1 shl 20
    }
}
