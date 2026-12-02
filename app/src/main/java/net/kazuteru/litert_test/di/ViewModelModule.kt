package net.kazuteru.litert_test.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ViewModelScoped
import net.kazuteru.litert_test.application.embedding.MemoIndexer
import net.kazuteru.litert_test.application.memo.AddMemoUseCase
import net.kazuteru.litert_test.application.memo.DeleteMemoUseCase
import net.kazuteru.litert_test.application.memo.GetMemosUseCase
import net.kazuteru.litert_test.application.model.ModelFileRepository
import net.kazuteru.litert_test.application.model.ModelLoader
import net.kazuteru.litert_test.application.model.ModelService
import net.kazuteru.litert_test.application.search.SearchMemosUseCase
import net.kazuteru.litert_test.domain.embedding.MemoEmbeddingRepository
import net.kazuteru.litert_test.domain.embedding.TextEmbedder
import net.kazuteru.litert_test.domain.memo.MemoRepository
import net.kazuteru.litert_test.domain.search.MemoPicker
import net.kazuteru.litert_test.infrastructure.litertlm.LiteRtLmModel

/**
 * ViewModel ごとに作る部品の作り方（Hilt への指示）。
 * [ViewModelScoped] を付けたものは、1つの ViewModel の中で同じ1つを使い回す。
 * 付けていないものは、必要とされるたびに新しく作る。
 */
@Module
@InstallIn(ViewModelComponent::class)
object ViewModelModule {

    // モデル本体は画面ごとに作り、画面が閉じられたら解放する（解放は MainViewModel が行う）。
    // 1つの LiteRtLmModel が、読み込み役・ベクトル化役（埋め込みモデル）・メモ選択役（LLM）を兼ねる。
    @Provides
    @ViewModelScoped
    fun liteRtLmModel(@ApplicationContext context: Context): LiteRtLmModel =
        LiteRtLmModel(context.cacheDir.path)

    @Provides
    fun modelLoader(model: LiteRtLmModel): ModelLoader = model

    @Provides
    fun textEmbedder(model: LiteRtLmModel): TextEmbedder = model

    @Provides
    fun memoPicker(model: LiteRtLmModel): MemoPicker = model

    // ViewModel と検索のユースケースが同じ MemoIndexer を使う（進み具合を共有するため）
    @Provides
    @ViewModelScoped
    fun memoIndexer(embeddingRepository: MemoEmbeddingRepository, embedder: TextEmbedder): MemoIndexer =
        MemoIndexer(embeddingRepository, embedder)

    @Provides
    fun addMemoUseCase(memoRepository: MemoRepository): AddMemoUseCase =
        AddMemoUseCase(memoRepository)

    @Provides
    fun deleteMemoUseCase(memoRepository: MemoRepository): DeleteMemoUseCase =
        DeleteMemoUseCase(memoRepository)

    @Provides
    fun getMemosUseCase(memoRepository: MemoRepository): GetMemosUseCase =
        GetMemosUseCase(memoRepository)

    @Provides
    fun searchMemosUseCase(
        memoRepository: MemoRepository,
        embeddingRepository: MemoEmbeddingRepository,
        embedder: TextEmbedder,
        picker: MemoPicker,
        indexer: MemoIndexer,
    ): SearchMemosUseCase =
        SearchMemosUseCase(memoRepository, embeddingRepository, embedder, picker, indexer)

    @Provides
    fun modelService(modelFiles: ModelFileRepository, loader: ModelLoader): ModelService =
        ModelService(modelFiles, loader)
}
