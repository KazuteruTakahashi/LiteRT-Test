package net.kazuteru.litert_test.application.model

import kotlinx.coroutines.test.runTest
import net.kazuteru.litert_test.application.FakeModelFiles
import net.kazuteru.litert_test.application.FakeModelLoader
import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** [ModelService] の、モデルの読み込み・失敗時の後始末と復帰・アンロードのテスト。 */
class ModelServiceTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    private val modelFiles by lazy { FakeModelFiles(tempDir.root) }
    private val loader = FakeModelLoader()
    private val service by lazy { ModelService(modelFiles, loader) }

    private fun embedding(name: String) = LoadedModel.Embedding(EmbeddingModelId(name))
    private fun ready(name: String) = ModelStatus.Ready(name, embedding(name))

    @Test
    fun import_loadsAndRemembersModel() = runTest {
        val result = service.import("gemma.litertlm")

        assertEquals(ModelResult.Loaded(embedding("gemma.litertlm")), result)
        assertEquals(ready("gemma.litertlm"), service.status.value)
        assertEquals(embedding("gemma.litertlm"), service.loadedModel)
        assertEquals("gemma.litertlm", modelFiles.savedModel?.name)
    }

    @Test
    fun import_ofLlmLoadsItAsLlm() = runTest {
        loader.llmNames += "gemma3.litertlm"

        val result = service.import("gemma3.litertlm")

        assertEquals(ModelResult.Loaded(LoadedModel.Llm), result)
        assertEquals(ModelStatus.Ready("gemma3.litertlm", LoadedModel.Llm), service.status.value)
        assertEquals(LoadedModel.Llm, service.loadedModel)
        assertEquals("gemma3.litertlm", modelFiles.savedModel?.name)
    }

    @Test
    fun import_ofLlmReplacesEmbeddingModel() = runTest {
        service.import("embedding.litertlm")
        loader.llmNames += "gemma3.litertlm"

        service.import("gemma3.litertlm")

        assertEquals(LoadedModel.Llm, service.loadedModel)
        assertEquals("gemma3.litertlm", modelFiles.savedModel?.name)
        assertEquals(listOf("embedding.litertlm", "gemma3.litertlm"), loader.loaded)
    }

    @Test
    fun import_ofNonModelFileKeepsPreviousState() = runTest {
        modelFiles.importFailure = UnsupportedModelFileException()

        val result = service.import("photo.jpg")

        assertEquals(ModelResult.NotAModelFile, result)
        assertEquals(ModelStatus.NotSelected, service.status.value)
    }

    @Test
    fun import_ofUnsupportedModelTypeForgetsFile() = runTest {
        loader.failures["unknown.litertlm"] = UnsupportedModelTypeException("UNKNOWN")

        val result = service.import("unknown.litertlm")

        assertEquals(ModelResult.UnsupportedModelType("UNKNOWN"), result)
        assertEquals(ModelStatus.Failed("unknown.litertlm"), service.status.value)
        assertNull(modelFiles.savedModel)
        assertFalse(modelFiles.forgotten.single().exists())
    }

    @Test
    fun import_ofUnsupportedModelTypeKeepsCurrentModel() = runTest {
        service.import("embedding.litertlm")
        loader.failures["unknown.litertlm"] = UnsupportedModelTypeException("UNKNOWN")

        val result = service.import("unknown.litertlm")

        assertEquals(ModelResult.UnsupportedModelType("UNKNOWN"), result)
        // 今までのモデルが使える状態に戻り、ファイルも記憶も残っている
        assertEquals(ready("embedding.litertlm"), service.status.value)
        assertTrue(modelFiles.savedModel!!.exists())
        assertEquals("embedding.litertlm", modelFiles.savedModel?.name)
        // 種類の確認で弾かれただけなので、今までのモデルは読み込み直していない
        assertEquals(listOf("embedding.litertlm"), loader.loaded)
    }

    @Test
    fun import_failingToLoadReloadsCurrentModel() = runTest {
        service.import("embedding.litertlm")
        loader.failures["broken.litertlm"] = IllegalStateException("broken")

        val result = service.import("broken.litertlm")

        assertTrue(result is ModelResult.LoadFailed)
        assertEquals(ready("embedding.litertlm"), service.status.value)
        assertEquals("embedding.litertlm", modelFiles.savedModel?.name)
        // 読み込みの途中で失敗したので、今までのモデルを読み込み直している
        assertEquals(listOf("embedding.litertlm", "embedding.litertlm"), loader.loaded)
    }

    @Test
    fun unload_freesModelAndForgetsIt() = runTest {
        service.import("gemma.litertlm")

        assertTrue(service.unload())

        assertTrue(loader.unloaded)
        assertEquals(ModelStatus.NotSelected, service.status.value)
        assertNull(modelFiles.savedModel)
        assertNull(service.loadedModel)
    }

    @Test
    fun unload_doesNothingWithoutModel() = runTest {
        assertFalse(service.unload())
        assertFalse(loader.unloaded)
    }

    @Test
    fun restoreSavedModel_loadsSavedModel() = runTest {
        service.import("gemma.litertlm")
        val restarted = ModelService(modelFiles, FakeModelLoader())

        val result = restarted.restoreSavedModel()

        assertEquals(ModelResult.Loaded(embedding("gemma.litertlm")), result)
    }

    @Test
    fun restoreSavedModel_forgetsUnsupportedModelType() = runTest {
        service.import("unknown.litertlm")
        val restarted = ModelService(
            modelFiles,
            FakeModelLoader().apply { failures["unknown.litertlm"] = UnsupportedModelTypeException("UNKNOWN") },
        )

        val result = restarted.restoreSavedModel()

        assertEquals(ModelResult.UnsupportedModelType("UNKNOWN"), result)
        assertNull(modelFiles.savedModel)
    }

    @Test
    fun restoreSavedModel_doesNothingWhenNoneSaved() = runTest {
        assertNull(service.restoreSavedModel())
        assertEquals(ModelStatus.NotSelected, service.status.value)
    }
}
