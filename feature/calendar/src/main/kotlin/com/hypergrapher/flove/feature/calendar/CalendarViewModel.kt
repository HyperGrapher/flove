package com.hypergrapher.flove.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.model.calendar.TogetherCountdowns
import com.hypergrapher.flove.core.model.feed.CoupleDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/** The day a state holds before it is loaded. The screen does not show it. */
private val PLACEHOLDER_DAY: LocalDate = LocalDate.of(1970, 1, 1)

/**
 * What the calendar shows. [days] holds the events of the month shown, by day, in the couple's time zone. [loaded] is
 * true once the events of the month shown have arrived, so an empty day is only called empty when it is known.
 */
data class CalendarUiState(
    val loaded: Boolean = false,
    val failed: Boolean = false,
    val zone: ZoneId = ZoneId.systemDefault(),
    val today: LocalDate = PLACEHOLDER_DAY,
    val selected: LocalDate = PLACEHOLDER_DAY,
    val days: Map<LocalDate, List<EventOccurrence>> = emptyMap(),
    val next: NextTogether? = null,
    val countdown: TogetherCountdown? = null,
    val now: Instant = Instant.EPOCH,
    val birthdayMissing: Boolean = false,
    val myId: String? = null,
    val myInitial: String = "",
    val partnerName: String = "",
    val partnerInitial: String = "",
) {
    val month: YearMonth get() = YearMonth.from(selected)
}

/**
 * The calendar: the day selected (its month is the one shown), the events of that month's grid from the server, the
 * next "together" countdown and the birthday prompt. The events are read again whenever a change arrives
 * ([CalendarRepository.changes]) and when the month changes.
 */
@HiltViewModel
class CalendarViewModel
    @Inject
    constructor(
        private val calendar: CalendarRepository,
        couples: CoupleRepository,
        profiles: ProfileRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val zone: StateFlow<ZoneId> =
            couples
                .observe()
                .map { snapshot -> CoupleDay.zoneOf(snapshot?.couple?.timezone) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, ZoneId.systemDefault())

        /** The day selected, or null until the first one is chosen (then it is today). */
        private val selectedDay = MutableStateFlow<LocalDate?>(null)

        private val ticks: Flow<Instant> =
            flow {
                while (true) {
                    emit(clock.now())
                    delay(TICK_MILLIS)
                }
            }

        private data class Loaded(
            val month: YearMonth,
            val result: Outcome<List<EventOccurrence>>,
        )

        private val loaded: Flow<Loaded> =
            combine(zone, selectedDay, calendar.changes) { z, day, _ ->
                z to
                    (day ?: clock.now().atZone(z).toLocalDate())
            }.mapLatest { (_, day) ->
                val month = YearMonth.from(day)
                Loaded(
                    month,
                    calendar.occurrences(
                        month.atDay(1).minusDays(GRID_DAYS),
                        month.atEndOfMonth().plusDays(GRID_DAYS),
                    ),
                )
            }

        private data class Clockwork(
            val zone: ZoneId,
            val selected: LocalDate?,
            val loaded: Loaded?,
            val next: NextTogether?,
            val now: Instant,
        )

        private data class People(
            val myId: String?,
            val myName: String,
            val birthdayMissing: Boolean,
            val partnerName: String,
        )

        private val loadedOrNone: Flow<Loaded?> = loaded.map<Loaded, Loaded?> { it }.onStart { emit(null) }

        val state: StateFlow<CalendarUiState> =
            combine(
                combine(zone, selectedDay, loadedOrNone, calendar.nextTogether, ticks) { z, day, result, next, now ->
                    Clockwork(z, day, result, next, now)
                },
                combine(profiles.observeMe(), profiles.observePartner()) { me, partner ->
                    People(
                        myId = me?.id,
                        myName = me?.displayName.orEmpty(),
                        // Missing until the profile is known: no prompt for a birthday that may be there.
                        birthdayMissing = me != null && me.birthday == null,
                        partnerName = partner?.displayName.orEmpty(),
                    )
                },
            ) { work, people -> work.toState(people) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CalendarUiState())

        private fun Clockwork.toState(people: People): CalendarUiState {
            val today = now.atZone(zone).toLocalDate()
            val day = selected ?: today
            val month = YearMonth.from(day)
            val current = loaded?.takeIf { it.month == month }
            val list = (current?.result as? Outcome.Success)?.value.orEmpty()
            return CalendarUiState(
                loaded = current?.result is Outcome.Success,
                failed = current?.result is Outcome.Failure,
                zone = zone,
                today = today,
                selected = day,
                days = list.groupBy { it.day }.mapValues { (_, events) -> events.sortedBy { it.startsAt } },
                next = next,
                countdown = next?.let { TogetherCountdowns.of(it.startsAt, now, zone, it.allDay) },
                now = now,
                birthdayMissing = people.birthdayMissing,
                myId = people.myId,
                myInitial = initialOf(people.myName),
                partnerName = people.partnerName,
                partnerInitial = initialOf(people.partnerName),
            )
        }

        /** Moves the selection a month back, keeping the day of the month where it can. */
        fun previousMonth() = moveMonth(-1)

        fun nextMonth() = moveMonth(1)

        private fun moveMonth(months: Long) {
            val base = selectedDay.value ?: clock.now().atZone(zone.value).toLocalDate()
            selectedDay.value = base.plusMonths(months)
        }

        fun select(day: LocalDate) {
            selectedDay.value = day
        }

        /** Reads the couple's events again (after a failed load). */
        fun retry() {
            viewModelScope.launch { calendar.refresh() }
        }

        /** Saves my birthday; the birthday event then appears on both calendars. */
        fun setBirthday(day: LocalDate) {
            viewModelScope.launch { calendar.setBirthday(day) }
        }

        private fun initialOf(name: String): String =
            name
                .trim()
                .firstOrNull()
                ?.uppercaseChar()
                ?.toString()
                .orEmpty()

        private companion object {
            /** The grid shows days of the neighbouring months too, so the range reaches a week beyond the month. */
            const val GRID_DAYS = 7L
            const val TICK_MILLIS = 30_000L
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
