package com.hypergrapher.flove.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.calendar.COMING_UP_DAYS
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.model.calendar.TogetherCountdowns
import com.hypergrapher.flove.core.model.calendar.comingUp
import com.hypergrapher.flove.core.model.feed.CoupleDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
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
    /** The next three events after today, shown while today is selected. */
    val comingUp: List<EventOccurrence> = emptyList(),
    val next: NextTogether? = null,
    val countdown: TogetherCountdown? = null,
    val now: Instant = Instant.EPOCH,
    val birthdayMissing: Boolean = false,
    /** Saving my birthday failed (M5): the prompt stays and says so. */
    val birthdayFailed: Boolean = false,
    val myId: String? = null,
    val myName: String = "",
    val myInitial: String = "",
    val partnerName: String = "",
    val partnerInitial: String = "",
) {
    val month: YearMonth get() = YearMonth.from(selected)
    val names: CoupleNames get() = CoupleNames(myId, myName, partnerName)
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
        private val birthdayFailed = MutableStateFlow(false)
        private var savingBirthday = false

        /** The "together" event a refresh was already asked for after it ended. */
        private var refreshedFor: NextTogether? = null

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

        /** Read again on another month, another zone or a change of the calendar, not on every day tapped (M6). */
        private val loaded: Flow<Loaded> =
            combine(
                combine(zone, selectedDay) { z, day -> z to YearMonth.from(day ?: clock.now().atZone(z).toLocalDate()) }
                    .distinctUntilChanged(),
                calendar.changes,
            ) { (_, month), _ -> month }.mapLatest { month ->
                Loaded(
                    month,
                    calendar.occurrences(
                        month.atDay(1).minusDays(GRID_DAYS),
                        month.atEndOfMonth().plusDays(GRID_DAYS),
                    ),
                )
            }

        /** The events after today, read once per change of the calendar or of the day. */
        private val upcoming: Flow<List<EventOccurrence>> =
            combine(
                combine(zone, ticks) { z, now -> now.atZone(z).toLocalDate() }.distinctUntilChanged(),
                calendar.changes,
            ) { today, _ -> today }
                .mapLatest { today ->
                    val result = calendar.occurrences(today.plusDays(1), today.plusDays(COMING_UP_DAYS))
                    comingUp((result as? Outcome.Success)?.value.orEmpty(), today)
                }.onStart { emit(emptyList()) }

        private data class Clockwork(
            val zone: ZoneId,
            val selected: LocalDate?,
            val loaded: Loaded?,
            val next: NextTogether?,
            val now: Instant,
            val upcoming: List<EventOccurrence> = emptyList(),
        )

        private data class People(
            val myId: String?,
            val myName: String,
            val birthdayMissing: Boolean,
            val partnerName: String,
            val birthdayFailed: Boolean,
        )

        private val loadedOrNone: Flow<Loaded?> = loaded.map<Loaded, Loaded?> { it }.onStart { emit(null) }

        val state: StateFlow<CalendarUiState> =
            combine(
                combine(
                    combine(
                        zone,
                        selectedDay,
                        loadedOrNone,
                        calendar.nextTogether,
                        ticks,
                    ) { z, day, result, next, now ->
                        Clockwork(z, day, result, next, now)
                    }.onEach(::refreshWhenOver),
                    upcoming,
                ) { work, events -> work.copy(upcoming = events) },
                combine(profiles.observeMe(), profiles.observePartner(), birthdayFailed) { me, partner, failed ->
                    People(
                        myId = me?.id,
                        myName = me?.displayName.orEmpty(),
                        // Missing until the profile is known: no prompt for a birthday that may be there.
                        birthdayMissing = me != null && me.birthday == null,
                        partnerName = partner?.displayName.orEmpty(),
                        birthdayFailed = failed,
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
            val together = next?.takeUnless { it.isOver(now, zone) }
            return CalendarUiState(
                loaded = current?.result is Outcome.Success,
                failed = current?.result is Outcome.Failure,
                zone = zone,
                today = today,
                selected = day,
                days = list.groupBy { it.day }.mapValues { (_, events) -> events.sortedBy { it.startsAt } },
                comingUp = if (day == today) upcoming else emptyList(),
                next = together,
                countdown = together?.let { TogetherCountdowns.of(it.startsAt, now, zone, it.allDay) },
                now = now,
                birthdayMissing = people.birthdayMissing,
                birthdayFailed = people.birthdayFailed,
                myId = people.myId,
                myName = people.myName,
                myInitial = initialOf(people.myName),
                partnerName = people.partnerName,
                partnerInitial = initialOf(people.partnerName),
            )
        }

        /** The shown event has ended (H2): read the calendar again, once, for the next one. */
        private fun refreshWhenOver(work: Clockwork) {
            val next = work.next ?: return
            if (next == refreshedFor || !next.isOver(work.now, work.zone)) return
            refreshedFor = next
            viewModelScope.launch { calendar.refresh() }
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

        /** Saves my birthday; the birthday event then appears on both calendars. A failure is shown (M5). */
        fun setBirthday(day: LocalDate) {
            if (savingBirthday) return
            savingBirthday = true
            birthdayFailed.value = false
            viewModelScope.launch {
                birthdayFailed.value = calendar.setBirthday(day) is Outcome.Failure
                savingBirthday = false
            }
        }

        init {
            // H2: opening the calendar reads the next "together" event again.
            viewModelScope.launch { calendar.refresh() }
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
