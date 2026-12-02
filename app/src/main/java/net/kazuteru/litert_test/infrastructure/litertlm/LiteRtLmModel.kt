package net.kazuteru.litert_test.infrastructure.litertlm

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ModelInfo
import com.google.ai.edge.litertlm.ModelType
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.kazuteru.litert_test.application.model.LoadedModel
import net.kazuteru.litert_test.application.model.ModelLoader
import net.kazuteru.litert_test.application.model.UnsupportedModelTypeException
import net.kazuteru.litert_test.domain.embedding.Embedded
import net.kazuteru.litert_test.domain.embedding.Embedding
import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId
import net.kazuteru.litert_test.domain.embedding.TextEmbedder
import net.kazuteru.litert_test.domain.memo.Memo
import net.kazuteru.litert_test.domain.memo.MemoContent
import net.kazuteru.litert_test.domain.search.MemoPicker
import net.kazuteru.litert_test.domain.search.SearchQuery
import java.io.File
import java.util.concurrent.Executors

/**
 * 端末内のファイルから読み込んだLiteRT-LMのモデル。埋め込みモデル（EmbeddingGemma など）と
 * 通常のLLM（Gemma3 など）のどちらか1つを読み込む。
 * モデルの読み込み・解放（[ModelLoader]）、文章のベクトル化（[TextEmbedder]、埋め込みモデルのとき）、
 * 関連するメモの選択（[MemoPicker]、LLMのとき）を行う。
 *
 * モデルを使う処理はすべて、専用のスレッド1本で順番に実行する。こうすると、読み込み・計算・
 * 解放が同時に走ってぶつかることがない（たとえば、計算している最中にモデルを閉じてしまう、など）。
 */
class LiteRtLmModel(private val cacheDir: String) : ModelLoader, TextEmbedder, MemoPicker {

    // モデル処理専用のスレッドと、そのスレッドで処理を動かすための仕組み
    private val executor = Executors.newSingleThreadExecutor()
    private val dispatcher = executor.asCoroutineDispatcher()

    // 読み込んでいるモデル。専用スレッドからしか触らないので、同時アクセスの心配はない。
    private var loaded: Loaded? = null

    override suspend fun load(model: File): LoadedModel = withContext(dispatcher) {
        // 本体を読み込む前に、モデルの種類だけを調べる。
        // 今のモデルを閉じるのはこの後なので、使えない種類のモデルが選ばれても今のモデルを使い続けられる
        val type = ModelInfo.from(model.path).use { it.modelType }
        val open: () -> Loaded = when (type) {
            ModelType.EMBEDDING -> ({ openEmbedding(model) })
            ModelType.LLM -> ({ openLlm(model) })
            else -> throw UnsupportedModelTypeException(type.name)
        }
        closeModel()
        val newLoaded = open()
        loaded = newLoaded
        newLoaded.toLoadedModel()
    }

    override suspend fun embedQuery(query: SearchQuery): Embedded<Embedding>? =
        withContext(dispatcher) {
            val model = loaded as? Loaded.Embedding ?: return@withContext null
            val embedding = model.engine
                .computeEmbedding(listOf(InputData.Text(EmbeddingGemmaPrompts.query(query.value))), EMBEDDING_OPTIONS)
                .embedding
            Embedded(model.id, Embedding(embedding))
        }

    override suspend fun embedMemos(contents: List<MemoContent>): Embedded<List<Embedding>>? =
        withContext(dispatcher) {
            val model = loaded as? Loaded.Embedding ?: return@withContext null
            val embeddings = model.engine
                .computeEmbeddingBatch(
                    contents.map { listOf(InputData.Text(EmbeddingGemmaPrompts.memo(it.value))) },
                    EMBEDDING_OPTIONS,
                )
                .map { Embedding(it.embedding) }
            Embedded(model.id, embeddings)
        }

    override suspend fun pick(query: SearchQuery, memos: List<Memo>): List<Memo>? =
        withContext(dispatcher) {
            val model = loaded as? Loaded.Llm ?: return@withContext null
            val picked = ArrayList<Memo>()
            // メモは決まった件数ずつに分けて、そのたびに新しい会話で問いかける（前の返答が影響しないように）
            for (batch in memos.chunked(LlmSearchPrompts.MAX_MEMOS_PER_PROMPT)) {
                // 新しい検索などで取り消されていたら、次の問いかけはせずに終わる
                ensureActive()
                val reply = model.engine.createConversation(LLM_CONVERSATION).use { conversation ->
                    conversation
                        .sendMessage(LlmSearchPrompts.prompt(query.value, batch.map { it.content.value }))
                        .text()
                }
                val indices = LlmSearchPrompts.parseNumbers(reply, batch.size).toSet()
                batch.filterIndexedTo(picked) { index, _ -> index in indices }
            }
            picked
        }

    // 実行中の処理があれば、終わるのを待ってから閉じる
    override suspend fun unload() = withContext(dispatcher) { closeModel() }

    // モデルを閉じて、専用スレッドも終わらせる
    override fun release() {
        executor.execute { closeModel() }
        executor.shutdown()
    }

    /** 埋め込みモデルを開く。専用スレッドから呼ぶこと。 */
    private fun openEmbedding(model: File): Loaded {
        val engine = EmbeddingEngine(
            EmbeddingEngineConfig(modelPath = model.path, backend = Backend.CPU(), cacheDir = cacheDir)
        )
        engine.initializeOrClose()
        // 同じファイル名で中身の違うファイルが後から選ばれることもあるので、
        // ファイルの大きさと、文章の作り方のバージョンも組み合わせてIDにする
        val id = EmbeddingModelId("${model.name}:${model.length()}:v${EmbeddingGemmaPrompts.VERSION}")
        return Loaded.Embedding(engine, id)
    }

    /** 通常のLLMを開く。専用スレッドから呼ぶこと。 */
    private fun openLlm(model: File): Loaded {
        val engine = Engine(
            EngineConfig(modelPath = model.path, backend = Backend.CPU(), cacheDir = cacheDir)
        )
        engine.initializeOrClose()
        return Loaded.Llm(engine)
    }

    // 初期化に失敗したら、確保しかけたものを片付けてから失敗を伝える
    private fun EmbeddingEngine.initializeOrClose() {
        try {
            initialize()
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    private fun Engine.initializeOrClose() {
        try {
            initialize()
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    // モデルを閉じる。専用スレッドから呼ぶこと。
    private fun closeModel() {
        loaded?.close()
        loaded = null
    }

    // LLMの返答から、文章の部分だけをつなげて取り出す
    private fun Message.text(): String =
        contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

    /** 読み込んでいるモデルの本体。種類によって持っているエンジンが違う。 */
    private sealed interface Loaded : AutoCloseable {
        fun toLoadedModel(): LoadedModel

        class Embedding(val engine: EmbeddingEngine, val id: EmbeddingModelId) : Loaded {
            override fun toLoadedModel() = LoadedModel.Embedding(id)
            override fun close() = engine.close()
        }

        class Llm(val engine: Engine) : Loaded {
            override fun toLoadedModel() = LoadedModel.Llm
            override fun close() = engine.close()
        }
    }

    private companion object {
        // ベクトルの長さを1にそろえる（類似度はベクトルの向きだけで比べるため）
        val EMBEDDING_OPTIONS = EmbeddingOptions(normalize = true)

        // LLMは毎回同じ答えになるよう、最も確率の高い語だけを選ばせる（topK = 1）。
        // 答えは番号の並びだけなので、生成する長さは短くてよい
        val LLM_CONVERSATION = ConversationConfig(
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 1.0),
            maxOutputToken = 128,
        )
    }
}
