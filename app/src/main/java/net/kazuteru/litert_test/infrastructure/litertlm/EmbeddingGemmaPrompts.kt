package net.kazuteru.litert_test.infrastructure.litertlm

/**
 * EmbeddingGemma に渡す文章の作り方。
 *
 * EmbeddingGemma は、文章の役割を前置きで伝えるように学習されている。
 * 検索語（問いかける側）とメモ（検索される文書の側）で、別々の前置きを付ける。
 */
object EmbeddingGemmaPrompts {

    /**
     * 文章の作り方のバージョン。前置きの文や埋め込みの設定を変えたら1つ上げる。
     * 上げるとモデルのIDが変わり、古い作り方で保存したベクトルは自動で計算し直される。
     */
    const val VERSION = 1

    /**
     * ベクトルにするメモ本文の最大文字数。これを超えた部分は切り捨てる。
     * とても長いメモが1件あるだけでベクトル化が長く止まってしまうのを防ぐため。
     */
    const val MAX_MEMO_CHARS = 1000

    /** 検索語に、検索用の前置きを付ける。 */
    fun query(text: String) = "task: search result | query: $text"

    /** メモ本文に、文書用の前置きを付ける（メモにはタイトルが無いので none とする）。 */
    fun memo(text: String) = "title: none | text: ${text.take(MAX_MEMO_CHARS)}"
}
