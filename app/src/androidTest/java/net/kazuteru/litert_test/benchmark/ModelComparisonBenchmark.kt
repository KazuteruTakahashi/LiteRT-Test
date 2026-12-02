package net.kazuteru.litert_test.benchmark

import android.os.Debug
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.SamplerConfig
import net.kazuteru.litert_test.domain.embedding.Embedding
import net.kazuteru.litert_test.domain.search.MemoSearchPolicy
import net.kazuteru.litert_test.infrastructure.litertlm.EmbeddingGemmaPrompts
import net.kazuteru.litert_test.infrastructure.litertlm.LlmSearchPrompts
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.system.measureTimeMillis

/**
 * 通常のLLM（Gemma3-1B）と埋め込みモデル（EmbeddingGemma）で、同じメモと同じ検索語を使って
 * 「検索語に関連するメモを探す」ときの、精度・メモリ使用量・速度を比べる計測。
 * 結果は、アプリの領域の files/benchmark-<llm|embedding>.json に保存する。
 *   adb shell run-as net.kazuteru.litert_test cat files/benchmark-llm.json
 *
 * 準備: 端末の Download フォルダに、次の2つのモデルファイルを置いておく。
 *   gemma3-1b-it-int4.litertlm / embeddinggemma-2-740m.litertlm
 *
 * 実行のしかた（connectedAndroidTest は終了時にアプリを削除してデータが消えるので使わない）:
 *   ./gradlew :app:installDebug :app:installDebugAndroidTest
 *   adb shell am instrument -w -e class net.kazuteru.litert_test.benchmark.ModelComparisonBenchmark#llm \
 *       net.kazuteru.litert_test.test/androidx.test.runner.AndroidJUnitRunner
 *   （#embedding も同じように実行する）
 * メモリを正しく比べるため、1回の実行で1つのモデルだけを測る（実行ごとにプロセスが新しくなる）。
 */
@RunWith(AndroidJUnit4::class)
class ModelComparisonBenchmark {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    /** LLMに、メモの一覧から関連するものの番号を答えさせる（アプリでLLMを選んだときの方式）。 */
    @Test
    fun llm() {
        val model = copyModel(LLM_MODEL)
        val pssBefore = pssMb()
        val engine = Engine(
            EngineConfig(modelPath = model.path, backend = Backend.CPU(), cacheDir = context.cacheDir.path)
        )
        val loadMs = measureTimeMillis { engine.initialize() }
        val pssLoaded = pssMb()

        val results = QUERIES.map { (query, expected) ->
            var reply = ""
            val ms = measureTimeMillis {
                // 前の質問が影響しないよう、検索語ごとに新しい会話にする
                reply = engine.createConversation(LLM_CONFIG).use { conversation ->
                    conversation.sendMessage(LlmSearchPrompts.prompt(query, MEMOS)).contents.contents
                        .filterIsInstance<Content.Text>().joinToString("") { it.text }
                }
            }
            val picked = LlmSearchPrompts.parseNumbers(reply, MEMOS.size).map { MEMOS[it] }.toSet()
            QueryResult(query, expected, picked, ms, reply)
        }
        val pssPeak = pssMb()
        engine.close()
        report("llm", model, loadMs, null, pssBefore, pssLoaded, pssPeak, results)
    }

    /** 埋め込みモデルでメモと検索語をベクトルにし、類似度がしきい値以上のメモを選ぶ（今のアプリの方式）。 */
    @Test
    fun embedding() {
        val model = copyModel(EMBEDDING_MODEL)
        val pssBefore = pssMb()
        val engine = EmbeddingEngine(
            EmbeddingEngineConfig(modelPath = model.path, backend = Backend.CPU(), cacheDir = context.cacheDir.path)
        )
        val loadMs = measureTimeMillis { engine.initialize() }
        val pssLoaded = pssMb()

        // メモのベクトルは、アプリと同じく先にまとめて計算しておく
        lateinit var memoVectors: List<Embedding>
        val indexMs = measureTimeMillis {
            memoVectors = engine
                .computeEmbeddingBatch(MEMOS.map { listOf(InputData.Text(EmbeddingGemmaPrompts.memo(it))) }, EMBEDDING_OPTIONS)
                .map { Embedding(it.embedding) }
        }

        val results = QUERIES.map { (query, expected) ->
            lateinit var similarities: List<Float>
            val ms = measureTimeMillis {
                val queryVector = Embedding(
                    engine.computeEmbedding(listOf(InputData.Text(EmbeddingGemmaPrompts.query(query))), EMBEDDING_OPTIONS)
                        .embedding
                )
                similarities = memoVectors.map { it.similarityTo(queryVector) }
            }
            val picked = MEMOS.filterIndexed { i, _ -> similarities[i] >= MemoSearchPolicy.MIN_SIMILARITY }.toSet()
            val detail = MEMOS.indices.sortedByDescending { similarities[it] }
                .joinToString(", ") { "%.3f %s".format(similarities[it], MEMOS[it]) }
            QueryResult(query, expected, picked, ms, detail)
        }
        val pssPeak = pssMb()
        engine.close()
        report("embedding", model, loadMs, indexMs, pssBefore, pssLoaded, pssPeak, results)
    }

    /** 1つの検索語の結果。 */
    private data class QueryResult(
        val query: String,
        val expected: Set<String>,
        val picked: Set<String>,
        val millis: Long,
        val detail: String,
    ) {
        val truePositives get() = (picked intersect expected).size
    }

    /** 結果をまとめて、ログに JSON で出す。 */
    private fun report(
        method: String,
        model: File,
        loadMs: Long,
        indexMs: Long?,
        pssBefore: Int,
        pssLoaded: Int,
        pssPeak: Int,
        results: List<QueryResult>,
    ) {
        // 全検索語をまとめて数える（マイクロ平均）
        val tp = results.sumOf { it.truePositives }
        val picked = results.sumOf { it.picked.size }
        val expected = results.sumOf { it.expected.size }
        val precision = if (picked == 0) 0.0 else tp.toDouble() / picked
        val recall = tp.toDouble() / expected
        val f1 = if (precision + recall == 0.0) 0.0 else 2 * precision * recall / (precision + recall)

        val json = JSONObject()
            .put("method", method)
            .put("model", model.name)
            .put("modelSizeMb", model.length() / (1 shl 20))
            .put("loadMs", loadMs)
            .put("indexMs", indexMs ?: JSONObject.NULL)
            .put("avgQueryMs", results.map { it.millis }.average().toLong())
            .put("pssBeforeMb", pssBefore)
            .put("pssLoadedMb", pssLoaded)
            .put("pssPeakMb", pssPeak)
            .put("precision", "%.2f".format(precision))
            .put("recall", "%.2f".format(recall))
            .put("f1", "%.2f".format(f1))
            .put("queries", JSONArray(results.map {
                JSONObject()
                    .put("query", it.query)
                    .put("ms", it.millis)
                    .put("hit", it.truePositives)
                    .put("picked", JSONArray(it.picked.toList()))
                    .put("missed", JSONArray((it.expected - it.picked).toList()))
                    .put("detail", it.detail)
            }))
        // ログは1行が長いと分割されるので、全体はファイルにも保存する（adb shell run-as で読み出せる）
        File(context.filesDir, "benchmark-$method.json").writeText(json.toString(2))
        Log.i(TAG, "$method: precision=$precision recall=$recall loadMs=$loadMs pssPeakMb=$pssPeak")
        assertEquals(QUERIES.size, results.size)
    }

    /** アプリのプロセス全体のメモリ使用量（PSS、MB）。 */
    private fun pssMb(): Int {
        System.gc()
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        return info.totalPss / 1024
    }

    /**
     * 端末の Download フォルダにあるモデルを、アプリの領域にコピーして返す。
     * アプリからは Download フォルダを直接読めないので、シェルの権限で読み出す。
     */
    private fun copyModel(name: String): File {
        val source = "/sdcard/Download/$name"
        val size = shell("stat -c %s $source").trim().toLongOrNull()
            ?: error("Model not found: $source")
        val dest = File(context.cacheDir, "benchmark/$name")
        if (dest.length() == size) return dest
        dest.parentFile!!.mkdirs()
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("cat $source"))
            .use { input -> dest.outputStream().use { input.copyTo(it, 1 shl 20) } }
        check(dest.length() == size) { "Copy of $source is incomplete" }
        return dest
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes().decodeToString() }

    private companion object {
        const val TAG = "ModelBenchmark"
        const val LLM_MODEL = "gemma3-1b-it-int4.litertlm"
        const val EMBEDDING_MODEL = "embeddinggemma-2-740m.litertlm"

        // 検索対象のメモ（英語6件・日本語6件）
        val MEMOS = listOf(
            "buy apples",
            "team meeting at 3pm",
            "banana smoothie recipe",
            "Apple Watch strap",
            "grape juice",
            "kiwi",
            "りんごを3個買う",
            "明日10時から営業会議",
            "バナナスムージーの作り方",
            "腕時計のバンドを交換する",
            "冷蔵庫の牛乳が切れそう",
            "歯医者の予約を入れる",
        )

        private val FRUIT = setOf(
            "buy apples", "banana smoothie recipe", "grape juice", "kiwi", "りんごを3個買う", "バナナスムージーの作り方",
        )
        private val DRINK = setOf("grape juice", "banana smoothie recipe", "バナナスムージーの作り方", "冷蔵庫の牛乳が切れそう")
        private val MEETING = setOf("team meeting at 3pm", "明日10時から営業会議")

        // 検索語と、その正解（関連するメモ）。日本語の検索語は、メモに文字列として含まれないものを選んでいる
        val QUERIES = linkedMapOf(
            "fruit" to FRUIT,
            "drink" to DRINK,
            "meeting" to MEETING,
            "dentist" to setOf("歯医者の予約を入れる"),
            "smartwatch" to setOf("Apple Watch strap", "腕時計のバンドを交換する"),
            "果物" to FRUIT,
            "飲み物" to DRINK,
            "打ち合わせ" to MEETING,
        )

        // LLMは毎回同じ答えになるよう、最も確率の高い語だけを選ばせる（topK = 1）
        val LLM_CONFIG = ConversationConfig(
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 1.0),
            maxOutputToken = 128,
        )

        val EMBEDDING_OPTIONS = EmbeddingOptions(normalize = true)
    }
}
