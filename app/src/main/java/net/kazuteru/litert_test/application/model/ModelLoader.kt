package net.kazuteru.litert_test.application.model

import java.io.File

/** モデルの読み込みと解放の約束。実物はインフラ層（LiteRT-LM）。 */
interface ModelLoader {

    /**
     * 今のモデルを閉じて [model] を読み込み、読み込んだモデルの種類を返す。数秒かかる。
     *
     * @throws UnsupportedModelTypeException ファイルの中身が、埋め込みモデルでもLLMでもなかった場合。
     *   このときは今のモデルを閉じずに、そのまま使える状態で残す。
     *   それ以外の例外のときは、今のモデルはもう閉じられている。
     */
    suspend fun load(model: File): LoadedModel

    /** 読み込んでいるモデルを閉じて、メモリを解放する。 */
    suspend fun unload()

    /** モデルを閉じて後片付けをする。画面が完全に閉じられるときに呼び、その後は使えない。 */
    fun release()
}

/** 選ばれたモデルは読み込めたが、埋め込みモデルでもLLMでもない、このアプリで使えない種類だったことを表す。 */
class UnsupportedModelTypeException(val type: String) :
    IllegalArgumentException("Unsupported model type: $type")
