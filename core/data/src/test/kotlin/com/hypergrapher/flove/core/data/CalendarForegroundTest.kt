package com.hypergrapher.flove.core.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Review M13 2026-12-22, H2: the next "together" event is read again when the app comes to the front. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarForegroundTest {
    @Test
    fun h2ComingToTheFrontReadsAtMostOnceAMinute() =
        runTest(timeout = 30.seconds) {
            val env = DataTestEnv(backgroundScope)
            try {
                runCurrent()

                fun reads() = env.calendarSource.calls.size
                env.calendar.refreshOnForeground()
                val first = reads()
                assertTrue(first > 0)
                env.calendar.refreshOnForeground()
                assertEquals(first, reads())
                env.clock.current = env.clock.current.plus(Duration.ofMinutes(2))
                env.calendar.refreshOnForeground()
                assertEquals(first * 2, reads())
            } finally {
                env.close()
            }
        }
}
