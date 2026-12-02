package net.kazuteru.litert_test.domain.memo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [MemoContent] の、作り方のルールと部分一致の判定のテスト。 */
class MemoContentTest {

    @Test
    fun of_trimsSurroundingSpaces() {
        assertEquals("りんごを買う", MemoContent.of("  りんごを買う\n")?.value)
    }

    @Test
    fun of_rejectsBlankText() {
        assertNull(MemoContent.of(""))
        assertNull(MemoContent.of("   \n "))
    }

    @Test
    fun contains_ignoresCase() {
        val content = MemoContent.of("Buy APPLES")!!
        assertTrue(content.contains("apple"))
        assertFalse(content.contains("banana"))
    }
}
