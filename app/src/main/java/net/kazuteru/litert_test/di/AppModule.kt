package net.kazuteru.litert_test.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import net.kazuteru.litert_test.application.model.ModelFileRepository
import net.kazuteru.litert_test.domain.embedding.MemoEmbeddingRepository
import net.kazuteru.litert_test.domain.memo.MemoRepository
import net.kazuteru.litert_test.infrastructure.database.MemoDatabase
import net.kazuteru.litert_test.infrastructure.database.SqliteMemoRepository
import net.kazuteru.litert_test.infrastructure.modelfile.ModelFileStore

/**
 * アプリ全体で1つだけ持つ部品の作り方（Hilt への指示）。
 * どの約束（インターフェース）にどの実物を差し込んでいるかは、
 * この [AppModule] と [ViewModelModule] だけを見れば分かる。
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    // 1つの SqliteMemoRepository が、メモの保存役とベクトルの保存役を兼ねる
    @Provides
    @Singleton
    fun sqliteMemoRepository(@ApplicationContext context: Context): SqliteMemoRepository =
        SqliteMemoRepository(MemoDatabase(context))

    @Provides
    fun memoRepository(repository: SqliteMemoRepository): MemoRepository = repository

    @Provides
    fun memoEmbeddingRepository(repository: SqliteMemoRepository): MemoEmbeddingRepository = repository

    @Provides
    @Singleton
    fun modelFileRepository(@ApplicationContext context: Context): ModelFileRepository =
        ModelFileStore(context)
}
