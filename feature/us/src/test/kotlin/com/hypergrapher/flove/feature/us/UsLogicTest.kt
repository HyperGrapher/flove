package com.hypergrapher.flove.feature.us

import com.hypergrapher.flove.core.designsystem.StreakDayState
import com.hypergrapher.flove.core.model.streak.StreakDay
import com.hypergrapher.flove.core.model.streak.StreakDayStatus
import com.hypergrapher.flove.core.model.streak.StreakState
import com.hypergrapher.flove.core.model.streak.StreakToday
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class UsLogicTest {
    private val today = LocalDate.of(2026, 12, 20) // a Sunday

    /** Seven couple days, oldest first; the last one is today. */
    private fun streak(
        vararg statuses: StreakDayStatus?,
        meDone: Boolean = false,
        partnerDone: Boolean = false,
    ) = StreakState(
        current = 4,
        longest = 9,
        freezesLeft = 1,
        freezesMax = 1,
        days = statuses.mapIndexed { i, status -> StreakDay(today.minusDays(6L - i), status) },
        today = StreakToday(today, meDone = meDone, partnerDone = partnerDone, done = false),
    )

    @Test
    fun weekShowsSettledDaysAsTheyAreAndTodayAsOpen() {
        val week =
            UsLogic.week(
                streak(
                    StreakDayStatus.Done,
                    StreakDayStatus.Frozen,
                    StreakDayStatus.Missed,
                    StreakDayStatus.Done,
                    StreakDayStatus.Done,
                    StreakDayStatus.Done,
                    null,
                ),
                letter = { it.dayOfWeek.name.take(1) },
            )
        assertEquals(
            listOf(
                StreakDayState.Done,
                StreakDayState.Frozen,
                StreakDayState.Missed,
                StreakDayState.Done,
                StreakDayState.Done,
                StreakDayState.Done,
                StreakDayState.Today,
            ),
            week.map { it.state },
        )
        assertEquals(today.dayOfWeek.name.take(1), week.last().label)
    }

    @Test
    fun anOpenPastDayCountsAsMissed() {
        assertEquals(StreakDayState.Missed, UsLogic.dayState(today.minusDays(2), null, today))
        assertEquals(StreakDayState.Today, UsLogic.dayState(today, null, today))
    }

    @Test
    fun hintFollowsWhoActedToday() {
        assertEquals(UsLogic.hint(StreakToday(today, false, false, false)), StreakHint.Keep)
        assertEquals(UsLogic.hint(StreakToday(today, true, false, false)), StreakHint.WaitingForPartner)
        assertEquals(UsLogic.hint(StreakToday(today, false, true, false)), StreakHint.WaitingForMe)
        assertEquals(UsLogic.hint(StreakToday(today, true, true, true)), StreakHint.Counted)
    }

    @Test
    fun aRecentNoteReadsAsItsWeekday() {
        // Tuesday the 15th is five days before the Sunday
        assertEquals("Tuesday", UsLogic.noteDayLabel(LocalDate.of(2026, 12, 15), today, Locale.ENGLISH))
        // the day itself reads as today's weekday too
        assertEquals("Sunday", UsLogic.noteDayLabel(today, today, Locale.ENGLISH))
    }

    @Test
    fun anOlderNoteReadsAsADate() {
        val label = UsLogic.noteDayLabel(LocalDate.of(2026, 12, 13), today, Locale.ENGLISH)
        assertTrue("expected a date with the year, got $label", label.contains("2026"))
        assertFalse(label, label.contains("Sunday"))
    }
}
