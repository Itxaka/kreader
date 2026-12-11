package dev.kreader.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class SpreadTest {
    @Test fun `single pages pass through`() {
        assertEquals(10, spreadCount(10, spread = false))
        assertEquals(7, spreadOf(7, spread = false))
        assertEquals(listOf(7), spreadPages(7, 10, spread = false))
    }

    @Test fun `cover stands alone and the rest pair up`() {
        assertEquals(listOf(0), spreadPages(0, 6, true))
        assertEquals(listOf(1, 2), spreadPages(1, 6, true))
        assertEquals(listOf(3, 4), spreadPages(2, 6, true))
        assertEquals(listOf(5), spreadPages(3, 6, true)) // odd one out at the end
    }

    @Test fun `spread count covers every page exactly once`() {
        for (count in 1..40) {
            val shown = (0 until spreadCount(count, true)).flatMap { spreadPages(it, count, true) }
            assertEquals("count=$count", (0 until count).toList(), shown)
        }
    }

    @Test fun `a page maps to the spread that shows it`() {
        for (count in 1..40) for (page in 0 until count) {
            assertEquals("count=$count page=$page", true, page in spreadPages(spreadOf(page, true), count, true))
        }
    }
}
