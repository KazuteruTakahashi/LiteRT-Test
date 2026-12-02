package net.kazuteru.litert_test

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4

import org.junit.Test
import org.junit.runner.RunWith

import org.junit.Assert.*

/**
 * 端末上で実行するテストの例。Android 端末（またはエミュレータ）で実行される。
 *
 * 詳しくは [テストのドキュメント](http://d.android.com/tools/testing) を参照。
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        // テスト対象のアプリの Context
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("net.kazuteru.litert_test", appContext.packageName)
    }
}