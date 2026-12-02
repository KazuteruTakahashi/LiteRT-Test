package net.kazuteru.litert_test.application.model

/** モデルの状態。 */
sealed interface ModelStatus {

    /** モデルを選んでいない（またはアンロードした）。 */
    data object NotSelected : ModelStatus

    /** 選ばれたファイルをコピーしている。[percent] は進み具合（分からないときは null）。 */
    data class Importing(val percent: Int?) : ModelStatus

    /** モデルを読み込んでいる。 */
    data class Loading(val name: String) : ModelStatus

    /** 使える状態。[model] は読み込んだモデルの種類。 */
    data class Ready(val name: String, val model: LoadedModel) : ModelStatus

    /** 読み込みに失敗した。 */
    data class Failed(val name: String) : ModelStatus

    /** コピー中・読み込み中で、別のモデルを選べない状態かどうか。 */
    val isBusy: Boolean get() = this is Importing || this is Loading

    /** アンロードできる状態（読み込んでいる、または読み込みに失敗した）かどうか。 */
    val canUnload: Boolean get() = this is Ready || this is Failed
}
