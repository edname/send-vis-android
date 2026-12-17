package io.github.edname.sendvis.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class FormatTest {
    @Test
    fun sizes() {
        assertEquals("592 B", formatSize(592))
        assertEquals("299 KB", formatSize(305_800))
        assertEquals("29.3 KB", formatSize(30_000))
        assertEquals("2.5 GB", formatSize(2_684_354_560L))
    }

    @Test
    fun dateTimeIsIso24h() {
        val saved = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Vilnius"))
            assertEquals("2026-12-17 14:45", formatDateTime(1_797_511_500_000L))
        } finally {
            TimeZone.setDefault(saved)
        }
    }
}
