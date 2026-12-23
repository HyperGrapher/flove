package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.model.feed.DayRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Review M10 L3: Us and Home count days with the couple day, and move on when the day starts. */
class CoupleTodayTest {
    @Test
    fun theDayChangesAtTheCouplesDayStart() =
        runTest {
            // Berlin, the day starts at 03:00: at 02:00 local (01:00Z) it is still the 17th
            val rule = MutableStateFlow<DayRule?>(null)
            val begin = Instant.parse("2026-12-18T01:00:00Z")
            val clock = Clock { begin.plusMillis(testScheduler.currentTime) }
            val seen = mutableListOf<LocalDate>()
            backgroundScope.launch { todayOf(rule, clock).collect { seen.add(it) } }
            runCurrent()
            assertEquals("nothing before the couple is known", emptyList<LocalDate>(), seen)
            rule.value = DayRule(ZoneId.of("Europe/Berlin"), 180)
            runCurrent()
            assertEquals(listOf(LocalDate.of(2026, 12, 17)), seen)
            advanceTimeBy(3_600_000L + 5_000)
            assertEquals(listOf(LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 18)), seen)
        }
}
