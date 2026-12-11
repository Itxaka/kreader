package dev.kreader

import dev.kreader.ui.formatBytes
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatBytesTest {
    @Test fun `picks the unit`() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("999 B", formatBytes(999))
        assertEquals("48 KB", formatBytes(48_500))
        assertEquals("312 MB", formatBytes(312_400_000))
        assertEquals("1.4 GB", formatBytes(1_400_000_000))
    }
}
