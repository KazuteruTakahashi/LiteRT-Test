package net.kazuteru.litert_test.di

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * アプリの起動時に最初に作られるクラス。
 * [HiltAndroidApp] を付けると、Hilt がここを起点に部品の組み立てを始める。
 * 何をどう組み立てるかは [AppModule] と [ViewModelModule] に書いてある。
 */
@HiltAndroidApp
class LiteRtTestApplication : Application()
