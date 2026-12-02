package net.kazuteru.litert_test.infrastructure.litertlm

/**
 * ファイルの先頭の数バイトを見て、LiteRT-LMのモデルファイル（.litertlm）かどうかを判定する。
 * 判定のしかたはLiteRT-LM本体と同じ。
 *
 * LiteRT-LMに渡す前に自分で確かめている理由: LiteRT-LM 0.18.0 は、認識できないファイルを渡されると
 * ファイル先頭の生のバイト列をそのままエラーメッセージに入れてしまう。そのメッセージが文字列として
 * 不正なため、アプリで受け止められる例外にならず、アプリごと強制終了してしまう。
 */
object LitertLmFile {

    /** モデルファイルの拡張子。 */
    const val EXTENSION = ".litertlm"

    /** [hasMagic] の判定に必要な、ファイル先頭のバイト数。 */
    const val HEADER_SIZE = 8

    /** .litertlm ファイルの先頭に必ず書かれている目印。 */
    private const val MAGIC = "LITERTLM"

    /** ファイルの先頭 [length] バイト（[header] に読み込んだもの）が、.litertlm の目印で始まるかを返す。 */
    fun hasMagic(header: ByteArray, length: Int = header.size): Boolean =
        length >= MAGIC.length && MAGIC.indices.all { header[it] == MAGIC[it].code.toByte() }

    /**
     * [fileName] の末尾が [EXTENSION] になるようにして返す。
     * LiteRT-LMは、ファイルの中身より先に拡張子を見てファイルの形式を判断するため。
     */
    fun fileNameFor(fileName: String): String =
        if (fileName.endsWith(EXTENSION, ignoreCase = true)) fileName else fileName + EXTENSION
}
