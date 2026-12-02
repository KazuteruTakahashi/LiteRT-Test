package net.kazuteru.litert_test.application

import net.kazuteru.litert_test.application.model.LoadedModel
import net.kazuteru.litert_test.application.model.ModelLoader
import net.kazuteru.litert_test.application.model.ModelFileRepository
import net.kazuteru.litert_test.domain.embedding.Embedded
import net.kazuteru.litert_test.domain.embedding.Embedding
import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId
import net.kazuteru.litert_test.domain.embedding.MemoEmbeddingRepository
import net.kazuteru.litert_test.domain.embedding.TextEmbedder
import net.kazuteru.litert_test.domain.memo.Memo
import net.kazuteru.litert_test.domain.memo.MemoContent
import net.kazuteru.litert_test.domain.memo.MemoId
import net.kazuteru.litert_test.domain.memo.MemoRepository
import net.kazuteru.litert_test.domain.search.MemoPicker
import net.kazuteru.litert_test.domain.search.SearchQuery
import java.io.File

// ユースケースのテスト用の偽物たち。SQLite や LiteRT-LM の代わりに、メモリ上で同じ約束を満たす。

/** メモとベクトルをメモリ上に保存する偽物のリポジトリ。 */
class FakeMemoStore : MemoRepository, MemoEmbeddingRepository {
    private val memos = mutableListOf<Memo>()

    /** 保存されたベクトル。メモのIDごとに、計算したモデルのIDと組で持つ。 */
    val embeddings = mutableMapOf<MemoId, Pair<EmbeddingModelId, Embedding>>()

    /** テストの準備用に、メモを順に追加する（suspend にしなくて済むように別に用意している）。 */
    fun seed(vararg texts: String) {
        texts.forEach { addNow(MemoContent.of(it)!!) }
    }

    override suspend fun add(content: MemoContent): MemoId = addNow(content)

    override suspend fun findAll(): List<Memo> = memos.sortedByDescending { it.id.value }

    override suspend fun delete(id: MemoId) {
        memos.removeAll { it.id == id }
        embeddings.remove(id)
    }

    override suspend fun findMemosWithoutEmbedding(modelId: EmbeddingModelId): List<Memo> =
        memos.filter { embeddings[it.id]?.first != modelId }.sortedBy { it.id.value }

    override suspend fun findEmbeddings(modelId: EmbeddingModelId): Map<MemoId, Embedding> =
        embeddings.filterValues { it.first == modelId }.mapValues { it.value.second }

    override suspend fun saveAll(modelId: EmbeddingModelId, embeddings: Map<MemoId, Embedding>) {
        embeddings.forEach { (memoId, embedding) -> this.embeddings[memoId] = modelId to embedding }
    }

    private fun addNow(content: MemoContent): MemoId {
        val id = MemoId(memos.size + 1L)
        memos += Memo(id, content, id.value)
        return id
    }
}

/**
 * 決まったベクトルを返す偽物のモデル。文章ごとのベクトルは [vectorOf] で決める。
 * [modelId] を null にすると「モデルが読み込まれていない」状態になる。
 */
class FakeEmbedder(
    var modelId: EmbeddingModelId? = EmbeddingModelId("fake"),
    private val vectorOf: (String) -> FloatArray = { floatArrayOf(1f, 0f) },
) : TextEmbedder {

    /** ベクトルにしたメモの本文（呼ばれた順）。 */
    val embeddedMemos = mutableListOf<String>()

    /** 検索語のベクトル化で投げる例外（null なら普通に計算する）。 */
    var queryFailure: Exception? = null

    override suspend fun embedQuery(query: SearchQuery): Embedded<Embedding>? {
        queryFailure?.let { throw it }
        val id = modelId ?: return null
        return Embedded(id, Embedding(vectorOf(query.value)))
    }

    override suspend fun embedMemos(contents: List<MemoContent>): Embedded<List<Embedding>>? {
        val id = modelId ?: return null
        embeddedMemos += contents.map { it.value }
        return Embedded(id, contents.map { Embedding(vectorOf(it.value)) })
    }
}

/**
 * 決まったメモを選ぶ偽物のLLM。[pickedTexts] に本文が含まれるメモを「関連する」と答える。
 * [loaded] を false にすると「モデルが読み込まれていない」状態になる。
 */
class FakeMemoPicker(
    var loaded: Boolean = true,
    private val pickedTexts: Set<String> = emptySet(),
) : MemoPicker {

    /** 問いかけられた検索語（呼ばれた順）。 */
    val queries = mutableListOf<String>()

    /** 選ぶときに投げる例外（null なら普通に選ぶ）。 */
    var failure: Exception? = null

    override suspend fun pick(query: SearchQuery, memos: List<Memo>): List<Memo>? {
        failure?.let { throw it }
        if (!loaded) return null
        queries += query.value
        return memos.filter { it.content.value in pickedTexts }
    }
}

/** モデルファイルの置き場所の偽物。[dir] の中に実際のファイルを作る。 */
class FakeModelFiles(private val dir: File) : ModelFileRepository {
    override var savedModel: File? = null

    /** 削除されたファイル。 */
    val forgotten = mutableListOf<File>()

    /** import で投げる例外（null なら普通にファイルを作る）。 */
    var importFailure: Exception? = null

    override suspend fun import(source: String, onProgress: (percent: Int?) -> Unit): File {
        importFailure?.let { throw it }
        onProgress(100)
        return File(dir, source).apply { writeText("model") }
    }

    override fun setCurrent(model: File) {
        savedModel = model
    }

    override fun forget(model: File) {
        forgotten += model
        model.delete()
        if (savedModel == model) savedModel = null
    }
}

/**
 * モデルの読み込み役の偽物。ファイル名が [llmNames] にあればLLM、それ以外は埋め込みモデルとして
 * 読み込み、埋め込みモデルのIDはファイル名そのままにする。
 */
class FakeModelLoader : ModelLoader {
    /** 読み込みに失敗させるファイル名と、そのとき投げる例外。 */
    val failures = mutableMapOf<String, Exception>()

    /** LLMとして読み込むファイル名。 */
    val llmNames = mutableSetOf<String>()

    /** 読み込みに成功したファイル名（呼ばれた順）。 */
    val loaded = mutableListOf<String>()
    var unloaded = false
    var released = false

    override suspend fun load(model: File): LoadedModel {
        failures[model.name]?.let { throw it }
        loaded += model.name
        unloaded = false
        return if (model.name in llmNames) LoadedModel.Llm else LoadedModel.Embedding(EmbeddingModelId(model.name))
    }

    override suspend fun unload() {
        unloaded = true
    }

    override fun release() {
        released = true
    }
}
