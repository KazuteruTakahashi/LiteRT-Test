package net.kazuteru.litert_test.infrastructure.litertlm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [LlmSearchPrompts] の、指示文の作り方と返答の読み取り方のテスト。 */
class LlmSearchPromptsTest {

    @Test
    fun prompt_numbersMemosFromOne() {
        val prompt = LlmSearchPrompts.prompt("果物", listOf("りんごを買う", "会議"))
        assertTrue(prompt.contains("検索語「果物」"))
        assertTrue(prompt.contains("1. りんごを買う\n2. 会議\n"))
    }

    @Test
    fun prompt_flattensAndTruncatesLongMemos() {
        val long = "a".repeat(LlmSearchPrompts.MAX_MEMO_CHARS + 50)
        val prompt = LlmSearchPrompts.prompt("x", listOf("1行目\n2行目", long))
        assertTrue(prompt.contains("1. 1行目 2行目\n"))
        assertTrue(prompt.contains("2. ${"a".repeat(LlmSearchPrompts.MAX_MEMO_CHARS)}\n"))
    }

    @Test
    fun parseNumbers_readsCommaSeparatedNumbersAsZeroBasedIndices() {
        assertEquals(listOf(0, 2, 6), LlmSearchPrompts.parseNumbers("1, 3, 7", count = 12))
    }

    @Test
    fun parseNumbers_ignoresOutOfRangeDuplicatesAndYears() {
        assertEquals(listOf(1, 0), LlmSearchPrompts.parseNumbers("2, 13, 0, 2024年, 1, 2", count = 12))
    }

    @Test
    fun parseNumbers_readsFullWidthDigitsAndSkipsThinking() {
        assertEquals(listOf(1), LlmSearchPrompts.parseNumbers("<think>1と3かな…</think>２", count = 3))
    }

    @Test
    fun parseNumbers_returnsEmptyForNone() {
        assertEquals(emptyList<Int>(), LlmSearchPrompts.parseNumbers("なし", count = 3))
    }
}
