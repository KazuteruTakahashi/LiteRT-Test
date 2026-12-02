package net.kazuteru.litert_test.presentation

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.kazuteru.litert_test.R
import net.kazuteru.litert_test.application.embedding.MemoIndexer
import net.kazuteru.litert_test.application.memo.AddMemoUseCase
import net.kazuteru.litert_test.application.memo.DeleteMemoUseCase
import net.kazuteru.litert_test.application.memo.GetMemosUseCase
import net.kazuteru.litert_test.application.model.LoadedModel
import net.kazuteru.litert_test.application.model.ModelService
import net.kazuteru.litert_test.application.model.ModelResult
import net.kazuteru.litert_test.application.search.SearchMemosUseCase
import net.kazuteru.litert_test.application.search.SearchMethod
import net.kazuteru.litert_test.application.search.SearchResult
import net.kazuteru.litert_test.domain.memo.MemoId
import net.kazuteru.litert_test.domain.search.MemoSearchPolicy
import net.kazuteru.litert_test.domain.search.SearchQuery

/**
 * 画面の状態を持ち、画面からの操作をユースケースに取り次ぐ。
 * 処理の中身はユースケース側にあり、ここでは呼び出しと、結果を画面の表示やメッセージに変えることだけを行う。
 * 画面を回転して Activity が作り直されても、このクラスは残るので処理が途切れない。
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val addMemoUseCase: AddMemoUseCase,
    private val deleteMemo: DeleteMemoUseCase,
    private val getMemos: GetMemosUseCase,
    private val searchMemos: SearchMemosUseCase,
    private val indexer: MemoIndexer,
    private val modelService: ModelService,
) : ViewModel() {

    // 一覧の状態（何を表示しているか）
    private val listState = MutableStateFlow(ListState())

    /** 画面の状態。一覧の状態に、モデルの状態とベクトル化の進み具合を合わせたもの。 */
    val uiState: StateFlow<UiState> =
        combine(listState, modelService.status, indexer.progress) { list, model, indexing ->
            UiState(list.rows, list.query, list.searchMode, list.searching, model, indexing)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState())

    // 一度だけ表示するメッセージ
    private val _messages = Channel<UiMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    // 一覧を更新している処理（全件表示か検索）。新しく始めるときは、前の処理を取り消す。
    private var listJob: Job? = null

    init {
        showAllMemos()
        // 前回使っていたモデルがあれば、自動で読み込む
        viewModelScope.launch {
            modelService.restoreSavedModel()?.let { handleModelResult(it) }
        }
    }

    /** 入力されたメモを保存して、一覧を更新する。埋め込みモデルが使える状態なら、そのメモのベクトル化も始める。 */
    fun addMemo(text: String) {
        viewModelScope.launch {
            if (addMemoUseCase(text)) {
                showAllMemos()
                startIndexing()
            }
        }
    }

    /**
     * IDが [id] のメモを削除して、一覧からも取り除く。
     * 検索中でも検索をやり直さず、今の一覧からその行だけを消す（LLM検索は1回に数十秒かかるため）。
     */
    fun removeMemo(id: MemoId) {
        viewModelScope.launch {
            deleteMemo(id)
            listState.update { it.copy(rows = it.rows.filter { row -> row.memo.id != id }) }
            send(R.string.message_memo_deleted)
        }
    }

    /** [text] に関連するメモを一覧に表示する。検索語が空なら、すべてのメモを表示する。 */
    fun search(text: String) {
        val query = SearchQuery.of(text)
        if (query == null) {
            showAllMemos()
            return
        }
        listJob?.cancel()
        listJob = viewModelScope.launch {
            listState.update { it.copy(query = query.value, searching = true) }
            val result = searchMemos(query, modelService.loadedModel)
            result.indexFailure?.let { send(R.string.message_index_failed, it.message) }
            result.searchFailure?.let { send(R.string.message_search_failed, it.message) }
            logScores(query, result)
            listState.update {
                it.copy(
                    rows = result.hits.map { hit -> MemoListItem(hit.memo, hit.similarity) },
                    searchMode = when (result.method) {
                        SearchMethod.SEMANTIC -> SearchMode.SEMANTIC
                        SearchMethod.LLM -> SearchMode.LLM
                        SearchMethod.KEYWORD -> SearchMode.KEYWORD
                    },
                    searching = false,
                )
            }
        }
    }

    /** ユーザーが選んだモデルファイル [uri] をコピーして読み込み、今のモデルと入れ替える。 */
    fun importModel(uri: Uri) {
        viewModelScope.launch {
            modelService.import(uri.toString())?.let { handleModelResult(it) }
        }
    }

    /** 読み込んでいるモデルをアンロードする。 */
    fun unloadModel() {
        viewModelScope.launch {
            if (modelService.unload()) send(R.string.message_unloaded)
        }
    }

    /** モデル操作の結果を、ベクトル化の開始やメッセージに変える。 */
    private suspend fun handleModelResult(result: ModelResult) {
        when (result) {
            is ModelResult.Loaded -> startIndexing()
            ModelResult.NotAModelFile -> send(R.string.message_not_a_model)
            is ModelResult.CopyFailed -> send(R.string.message_import_failed, result.error.message)
            is ModelResult.UnsupportedModelType -> send(R.string.message_unsupported_model_type, result.type)
            is ModelResult.LoadFailed -> send(R.string.message_load_failed, result.error.message)
        }
    }

    /** 埋め込みモデルが使える状態なら、裏でベクトル化を始める（LLMのときはベクトルを使わないので何もしない）。 */
    private fun startIndexing() {
        val modelId = (modelService.loadedModel as? LoadedModel.Embedding)?.id ?: return
        viewModelScope.launch {
            indexer.indexPending(modelId)?.let { send(R.string.message_index_failed, it.message) }
        }
    }

    /** すべてのメモを新しい順に一覧に表示する（検索は解除する）。 */
    private fun showAllMemos() {
        listJob?.cancel()
        listJob = viewModelScope.launch {
            val memos = getMemos()
            listState.value = ListState(rows = memos.map { MemoListItem(it) })
        }
    }

    private suspend fun send(resId: Int, detail: String? = null) {
        _messages.send(UiMessage(resId, detail))
    }

    /**
     * 全メモと検索語の類似度をログに出す。しきい値 [MemoSearchPolicy.MIN_SIMILARITY] を調整するときに使う。
     * 普段は出ない。`adb shell setprop log.tag.MainViewModel DEBUG` を実行すると出るようになる。
     */
    private fun logScores(query: SearchQuery, result: SearchResult) {
        if (result.scored.isEmpty() || !Log.isLoggable(TAG, Log.DEBUG)) return
        val lines = result.scored.joinToString("\n") { hit ->
            "  ${hit.similarity?.let { "%.3f".format(it) } ?: "  -  "} ${hit.memo.content.value}"
        }
        Log.d(TAG, "similarities to \"${query.value}\":\n$lines")
    }

    // 画面が完全に閉じられるときに呼ばれる。モデルを閉じる。
    override fun onCleared() {
        modelService.close()
    }

    /** 一覧の状態。 */
    private data class ListState(
        val rows: List<MemoListItem> = emptyList(),
        val query: String = "",
        val searchMode: SearchMode = SearchMode.NONE,
        val searching: Boolean = false,
    )

    private companion object {
        const val TAG = "MainViewModel"
    }
}
