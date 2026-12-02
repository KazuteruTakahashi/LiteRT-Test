package net.kazuteru.litert_test.application.model

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * モデル（埋め込みモデルまたはLLM）の選択・読み込み・起動時の復元・アンロードを受け持つ。
 * 今のモデルの状態は [status] で知らせる。
 */
class ModelService(
    private val modelFiles: ModelFileRepository,
    private val loader: ModelLoader,
) {
    private val _status = MutableStateFlow<ModelStatus>(ModelStatus.NotSelected)

    /** 今のモデルの状態。 */
    val status: StateFlow<ModelStatus> = _status.asStateFlow()

    /** 読み込んでいるモデル。使える状態でなければ null。 */
    val loadedModel: LoadedModel?
        get() = (status.value as? ModelStatus.Ready)?.model

    /** 前回使っていたモデルがあれば読み込む。覚えているモデルが無ければ何もせず null を返す。 */
    suspend fun restoreSavedModel(): ModelResult? {
        val model = modelFiles.savedModel ?: return null
        val result = load(model)
        if (result is ModelResult.UnsupportedModelType) {
            // 使えない種類のモデルなので、何度読み込んでも使えない。ファイルごと忘れる
            modelFiles.forget(model)
        }
        return result
    }

    /**
     * ユーザーが選んだファイル [source] をコピーして読み込み、今のモデルと入れ替える。
     * 新しいモデルが使えなかったときは、それまで使えていたモデルに戻す。
     * コピー中・読み込み中に呼ばれたときは何もせず null を返す。
     */
    suspend fun import(source: String): ModelResult? {
        val previous = _status.value
        if (previous.isBusy) return null
        // 新しいモデルが使えなかったときに戻れるよう、今使えているモデルのファイルを控えておく
        val previousModel = if (previous is ModelStatus.Ready) modelFiles.savedModel else null
        _status.value = ModelStatus.Importing(null)
        val model = try {
            modelFiles.import(source) { percent -> _status.value = ModelStatus.Importing(percent) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // コピーに失敗しただけなので、それまでのモデルは読み込まれたまま使える
            _status.value = previous
            return if (e is UnsupportedModelFileException) {
                ModelResult.NotAModelFile
            } else {
                ModelResult.CopyFailed(e)
            }
        }
        val result = load(model)
        if (result is ModelResult.Loaded) {
            // 次回起動時も自動で読み込むようにし、古いモデルのファイルは消す
            modelFiles.setCurrent(model)
        } else {
            // 読み込めなかったファイルは残しても使えないので消す（今までのモデルのファイルは残っている）
            modelFiles.forget(model)
            restorePrevious(previous, previousModel, result)
        }
        return result
    }

    /** 新しいモデルが使えなかったとき、それまで使えていたモデル [previousModel] の状態に戻す。 */
    private suspend fun restorePrevious(previous: ModelStatus, previousModel: File?, failure: ModelResult) {
        // もともと使えるモデルが無かったときは、失敗した状態のままにする
        if (previous !is ModelStatus.Ready || previousModel == null) return
        if (failure is ModelResult.UnsupportedModelType) {
            // 種類の確認で弾かれたときは、今までのモデルは閉じられていないので、状態を戻すだけでよい
            _status.value = previous
        } else {
            // 読み込みの途中で失敗したときは、今までのモデルはもう閉じられているので読み込み直す
            load(previousModel)
        }
    }

    /**
     * 読み込んでいるモデルを閉じてメモリを解放し、次回起動時にも読み込まないようにする。
     * アプリ専用の領域にコピーしたモデルファイルも削除する。メモのベクトルは残るので、
     * 同じモデルを選び直せば計算し直さずにそのまま使える。
     *
     * @return アンロードしたら true。アンロードするモデルが無かったときは false。
     */
    suspend fun unload(): Boolean {
        if (!_status.value.canUnload) return false
        loader.unload()
        modelFiles.savedModel?.let(modelFiles::forget)
        _status.value = ModelStatus.NotSelected
        return true
    }

    /** モデルを閉じて後片付けをする。画面が完全に閉じられるときに呼ぶ。 */
    fun close() {
        loader.release()
    }

    /** [model] を読み込み、状態を更新する。ファイルを覚える・消す・元に戻すといった後始末は呼び出し側で行う。 */
    private suspend fun load(model: File): ModelResult {
        _status.value = ModelStatus.Loading(model.name)
        return try {
            val loaded = loader.load(model)
            _status.value = ModelStatus.Ready(model.name, loaded)
            ModelResult.Loaded(loaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnsupportedModelTypeException) {
            _status.value = ModelStatus.Failed(model.name)
            ModelResult.UnsupportedModelType(e.type)
        } catch (e: Exception) {
            _status.value = ModelStatus.Failed(model.name)
            ModelResult.LoadFailed(e)
        }
    }
}
