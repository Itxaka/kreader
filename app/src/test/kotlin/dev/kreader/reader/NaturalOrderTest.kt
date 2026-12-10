package dev.kreader.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalOrderTest {
    @Test fun `numbers compare by value`() {
        assertTrue(NaturalOrder.compare("page2.jpg", "page10.jpg") < 0)
        assertTrue(NaturalOrder.compare("page10.jpg", "page9.jpg") > 0)
    }

    @Test fun `leading zeros do not matter`() {
        assertEquals(0, NaturalOrder.compare("p001", "p1"))
        assertTrue(NaturalOrder.compare("p002", "p10") < 0)
    }

    @Test fun `case is ignored and folders sort first by name`() {
        assertTrue(NaturalOrder.compare("A/1.jpg", "b/1.jpg") < 0)
        assertEquals(listOf("1.jpg", "2.jpg", "10.jpg", "11.jpg"), listOf("10.jpg", "2.jpg", "11.jpg", "1.jpg").sortedWith(NaturalOrder))
    }

    @Test fun `prefix sorts before longer name`() {
        assertTrue(NaturalOrder.compare("cover", "cover2") < 0)
    }
}
