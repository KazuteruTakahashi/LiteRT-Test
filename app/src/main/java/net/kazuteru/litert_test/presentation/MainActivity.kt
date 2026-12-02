package net.kazuteru.litert_test.presentation

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import net.kazuteru.litert_test.R
import net.kazuteru.litert_test.application.model.LoadedModel
import net.kazuteru.litert_test.application.model.ModelStatus
import net.kazuteru.litert_test.databinding.ActivityMainBinding

/**
 * アプリの唯一の画面。上から順に、メモの入力欄、検索欄、メモの一覧を表示する。
 * 実際の処理は [MainViewModel] に任せ、この画面は入力の受け付けと表示だけを行う。
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    // ViewModel の作り方（必要な部品の組み立て）は Hilt に任せる
    private val viewModel: MainViewModel by viewModels()
    // 行のゴミ箱が押されたら、そのメモを削除する
    private val memoAdapter = MemoAdapter(onDelete = { viewModel.removeMemo(it.id) })

    // 最後に一覧へ渡したリスト。一覧以外（モデルの状態など）だけが変わったときに、
    // 一覧を作り直さずに済ませるために使う。
    private var shownRows: List<MemoListItem>? = null

    // モデルファイルを選ぶ画面を開く。モデルファイルには決まったファイルの種類（MIMEタイプ）が
    // 無いので、どのファイルでも選べるようにしている。
    private val pickModel =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(viewModel::importModel)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // ステータスバー・ナビゲーションバー・キーボードに重ならないよう、画面の周りに余白を付ける
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val bars =
                insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime(),
                )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setSupportActionBar(binding.toolbar)

        // メモの一覧（行の間に区切り線を入れる）
        val content = binding.content
        content.memoList.adapter = memoAdapter
        content.memoList.addItemDecoration(
            DividerItemDecoration(this, DividerItemDecoration.VERTICAL),
        )

        // メモの追加: 「追加」ボタン、またはキーボードの完了キー
        content.addButton.setOnClickListener { addMemo() }
        content.memoInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_DONE) return@setOnEditorActionListener false
            addMemo()
            true
        }

        // 検索: キーボードの検索キーで実行する（1文字入力するたびに検索すると重いため）
        content.searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            // キーボードを閉じて、結果が見えるようにする
            content.searchInput.clearFocus()
            WindowCompat
                .getInsetsController(window, content.searchInput)
                .hide(WindowInsetsCompat.Type.ime())
            viewModel.search(content.searchInput.text.toString())
            true
        }
        // 検索欄を空にしたら、すべてのメモの表示に戻す
        content.searchInput.doAfterTextChanged { text ->
            if (text.isNullOrBlank() &&
                viewModel.uiState.value.query
                    .isNotEmpty()
            ) {
                viewModel.search("")
            }
        }

        // 画面が表示されている間だけ、ViewModel の状態とメッセージを受け取って画面に反映する
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    var modelStatus: ModelStatus? = null
                    viewModel.uiState.collect { state ->
                        render(state)
                        // モデルの状態が変わったら、ツールバーのボタンを更新する
                        if (state.model != modelStatus) {
                            modelStatus = state.model
                            invalidateOptionsMenu()
                        }
                    }
                }
                launch {
                    // メッセージは、画面の下に一時的に表示する
                    viewModel.messages.collect { message ->
                        Snackbar
                            .make(
                                binding.root,
                                getString(message.resId, message.detail.orEmpty()),
                                Snackbar.LENGTH_LONG,
                            ).show()
                    }
                }
            }
        }
    }

    /** 入力欄のメモを保存して、入力欄を空にする。 */
    private fun addMemo() {
        val input = binding.content.memoInput
        val text = input.text?.toString().orEmpty()
        if (text.isBlank()) return
        viewModel.addMemo(text)
        input.text = null
        // 追加したメモはすべてのメモの一覧に表示されるので、検索欄も空にして検索を解除する
        binding.content.searchInput.text = null
    }

    /** 画面の状態 [state] を、画面の表示に反映する。 */
    private fun render(state: UiState) {
        // ツールバーのタイトルの下に、モデルの状態を表示する
        supportActionBar?.subtitle =
            when (val model = state.model) {
                ModelStatus.NotSelected -> {
                    getString(R.string.model_not_selected)
                }

                is ModelStatus.Importing -> {
                    model.percent
                        ?.let { getString(R.string.model_importing_percent, it) }
                        ?: getString(R.string.model_importing)
                }

                is ModelStatus.Loading -> {
                    getString(R.string.model_loading, model.name)
                }

                is ModelStatus.Ready -> {
                    when (model.model) {
                        is LoadedModel.Embedding -> {
                            state.indexing
                                ?.let {
                                    getString(R.string.model_indexing, model.name, it.done, it.total)
                                }
                                ?: getString(R.string.model_ready_embedding, model.name)
                        }

                        LoadedModel.Llm -> {
                            getString(R.string.model_ready_llm, model.name)
                        }
                    }
                }

                is ModelStatus.Failed -> {
                    getString(R.string.model_failed, model.name)
                }
            }

        // 一覧の見出し（何の一覧か、何件あるか）と、検索中の進行表示
        val content = binding.content
        content.searchProgress.isVisible = state.searching
        content.listLabel.text =
            when {
                state.searching -> {
                    getString(R.string.label_searching, state.query)
                }

                state.searchMode == SearchMode.SEMANTIC -> {
                    getString(R.string.label_semantic_results, state.query, state.rows.size)
                }

                state.searchMode == SearchMode.LLM -> {
                    getString(R.string.label_llm_results, state.query, state.rows.size)
                }

                state.searchMode == SearchMode.KEYWORD -> {
                    getString(R.string.label_keyword_results, state.query, state.rows.size)
                }

                else -> {
                    getString(R.string.label_all, state.rows.size)
                }
            }

        if (state.rows !== shownRows) {
            shownRows = state.rows
            // 検索結果や新しいメモを表示するときは、一覧の先頭までスクロールする。
            // そうしないと、元の表示位置より上に追加された項目が画面の外に隠れてしまう。
            memoAdapter.submitList(state.rows) { content.memoList.scrollToPosition(0) }
        }
        // 表示するメモが1件も無いときの案内
        content.emptyText.isVisible = !state.searching && state.rows.isEmpty()
        content.emptyText.setText(
            if (state.searchMode == SearchMode.NONE) R.string.empty_memos else R.string.empty_results,
        )
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    // ツールバーのボタンの有効・表示を、モデルの状態に合わせて切り替える
    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val model = viewModel.uiState.value.model
        // コピー中・読み込み中は、別のモデルを選べないようにする
        menu.findItem(R.id.action_select_model).isEnabled = !model.isBusy
        // アンロードボタンは、モデルを読み込んでいる（または読み込みに失敗した）ときだけ表示する
        menu.findItem(R.id.action_unload_model).isVisible = model.canUnload
        return super.onPrepareOptionsMenu(menu)
    }

    // ツールバーのボタンが押されたときの処理
    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            R.id.action_select_model -> {
                pickModel.launch(arrayOf("*/*"))
                true
            }

            R.id.action_unload_model -> {
                viewModel.unloadModel()
                true
            }

            else -> {
                super.onOptionsItemSelected(item)
            }
        }
}
