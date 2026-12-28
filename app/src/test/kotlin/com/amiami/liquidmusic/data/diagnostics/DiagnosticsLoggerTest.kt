package com.amiami.liquidmusic.data.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class DiagnosticsLoggerTest {
    @Test
    fun enforces300EntryRingBufferAndFormatsEntries() {
        var now = 1_700_000_000_000L
        val logger = DiagnosticsLogger(maxEntries = 300, clock = { now })

        repeat(325) { i ->
            now += 1000L
            logger.info("entry-$i")
        }

        val snapshot = logger.snapshot()
        assertEquals(300, snapshot.size)
        assertEquals("entry-25", snapshot.first().message)
        assertEquals("entry-324", snapshot.last().message)

        logger.error("boom", IllegalStateException("bad state"))
        val exported = logger.exportText(footer = "Android 15", zoneId = ZoneOffset.UTC)
        assertTrue(exported.contains("[ERR] boom IllegalStateException: bad state"))
        assertTrue(exported.endsWith("Android 15"))

        logger.clear()
        assertTrue(logger.snapshot().isEmpty())
    }
}
