package net.kazuteru.litert_test.domain.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** [SearchQuery] の、作り方のルールのテスト。 */
class SearchQueryTest {

    @Test
    fun of_trimsSurroundingSpaces() {
        assertEquals("果物", SearchQuery.of(" 果物 ")?.value)
    }

    @Test
    fun of_rejectsBlankText() {
        assertNull(SearchQuery.of("  "))
    }
}
