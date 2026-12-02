package net.kazuteru.litert_test.presentation

import androidx.annotation.StringRes
import net.kazuteru.litert_test.application.embedding.IndexProgress
import net.kazuteru.litert_test.application.model.ModelStatus
import net.kazuteru.litert_test.domain.memo.Memo

/** 一覧に何を表示しているか。 */
enum class SearchMode {
    /** 検索していない。すべてのメモを表示している。 */
    NONE,

    /** 意味検索（埋め込みモデル）の結果。ベクトルの類似度が高い順に並んでいる。 */
    SEMANTIC,

    /** LLM検索の結果。LLMが関連すると答えたメモを、新しい順に並べている。 */
    LLM,

    /** モデルが使えなかったので、検索語をそのまま含むメモを探した結果（部分一致）。 */
    KEYWORD,
}

/** 一覧の1行に表示するメモ。検索中は検索語との類似度も持つ（検索していないときは null）。 */
data class MemoListItem(
    val memo: Memo,
    val similarity: Float? = null,
)

/** 画面に表示する内容をひとまとめにしたもの。この値が変わるたびに画面を描き直す。 */
data class UiState(
    /** 一覧に表示するメモ。 */
    val rows: List<MemoListItem> = emptyList(),
    /** 検索語。検索していないときは空文字。 */
    val query: String = "",
    val searchMode: SearchMode = SearchMode.NONE,
    /** 検索の処理中かどうか。 */
    val searching: Boolean = false,
    val model: ModelStatus = ModelStatus.NotSelected,
    /** メモをベクトル化している間だけ、その進み具合が入る。それ以外のときは null。 */
    val indexing: IndexProgress? = null,
)

/** 画面の下に一時的に表示するメッセージ。文字列 [resId] に [detail]（エラーの内容など）を埋め込む。 */
data class UiMessage(@param:StringRes val resId: Int, val detail: String? = null)
