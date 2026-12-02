package net.kazuteru.litert_test.application.model

/** モデルを選んだり読み込んだりした結果。 */
sealed interface ModelResult {

    /** 読み込めた。 */
    data class Loaded(val model: LoadedModel) : ModelResult

    /** 選ばれたファイルが LiteRT-LM のモデルファイル（.litertlm）ではなかった。何もコピーしていない。 */
    data object NotAModelFile : ModelResult

    /** ファイルのコピーに失敗した。それまでのモデルはそのまま使える。 */
    data class CopyFailed(val error: Exception) : ModelResult

    /** 埋め込みモデルでもLLMでもない、使えない種類のモデルだった。コピーしたファイルは削除済み。 */
    data class UnsupportedModelType(val type: String) : ModelResult

    /** 読み込みに失敗した。 */
    data class LoadFailed(val error: Exception) : ModelResult
}
