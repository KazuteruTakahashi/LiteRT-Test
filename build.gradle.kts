// プロジェクト全体のビルド設定。すべてのモジュールに共通する設定をここに書く。
plugins {
    alias(libs.plugins.android.application) apply false
    // 指定した版の Kotlin を使えるようにするだけ（apply false）。
    // Kotlin の組み込み自体は、AGP（Android Gradle Plugin）が行う。
    alias(libs.plugins.kotlin.android) apply false
    // 依存性の注入（Hilt）と、そのコードを自動で作る仕組み（KSP）。使うのは app モジュール。
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
}