package net.kazuteru.litert_test.infrastructure.litertlm

import org.junit.Assert.assertEquals
import org.junit.Test

/** [EmbeddingGemmaPrompts] の、前置きの付け方のテスト。 */
class EmbeddingGemmaPromptsTest {

    @Test
    fun query_addsSearchPrefix() {
        assertEquals("task: search result | query: 果物", EmbeddingGemmaPrompts.query("果物"))
    }

    @Test
    fun memo_addsDocumentPrefixAndCutsLongText() {
        val text = EmbeddingGemmaPrompts.memo("x".repeat(EmbeddingGemmaPrompts.MAX_MEMO_CHARS + 10))
        assertEquals("title: none | text: " + "x".repeat(EmbeddingGemmaPrompts.MAX_MEMO_CHARS), text)
    }
}
