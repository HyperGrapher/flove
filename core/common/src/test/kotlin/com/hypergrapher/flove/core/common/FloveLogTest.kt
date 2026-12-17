package com.hypergrapher.flove.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class FloveLogTest {
    @Before
    fun reset() {
        FloveLog.clear()
        FloveLog.useClock { Instant.parse("2026-12-18T10:00:00Z") }
    }

    @Test
    fun linesCarryTimeLevelAndTag() {
        FloveLog.i("sync", "couple changed")
        assertEquals(listOf("2026-12-18T10:00:00Z I/sync couple changed"), FloveLog.snapshot())
    }

    @Test
    fun theBufferKeepsTheNewestLines() {
        repeat(FloveLog.CAPACITY + 10) { FloveLog.d("t", "line $it") }
        val lines = FloveLog.snapshot()
        assertEquals(FloveLog.CAPACITY, lines.size)
        assertTrue(lines.first().endsWith("line 10"))
        assertTrue(lines.last().endsWith("line ${FloveLog.CAPACITY + 9}"))
    }

    @Test
    fun longLinesAreCut() {
        FloveLog.e("t", "x".repeat(1_000))
        assertEquals(300, FloveLog.snapshot().single().length)
    }

    @Test
    fun clearEmptiesTheBuffer() {
        FloveLog.w("t", "a")
        FloveLog.clear()
        assertTrue(FloveLog.snapshot().isEmpty())
    }
}
