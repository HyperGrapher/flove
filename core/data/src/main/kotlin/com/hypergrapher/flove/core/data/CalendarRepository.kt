package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.CalendarDao
import com.hypergrapher.flove.core.database.toEntity
import com.hypergrapher.flove.core.database.toModel
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.calendar.EventAnswer
import com.hypergrapher.flove.core.model.calendar.EventAnswerState
import com.hypergrapher.flove.core.model.calendar.EventDraft
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.EventSnapshot
import com.hypergrapher.flove.core.model.calendar.HOME_RANGE_DAYS
import com.hypergrapher.flove.core.model.calendar.HiddenEvent
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.network.CalendarDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The shared calendar (docs/design/02-backend.md 4.9). The month and day lists are read from the server for the range
 * on screen; Room keeps the event list for the feed's Needs you rule and [nextTogether] is the Home countdown. Every
 * write goes to the function and then refreshes, so the screens show the server's answer. [changes] counts the
 * refreshes: an open calendar reads its range again when it changes.
 */
@Singleton
class CalendarRepository
    @Inject
    constructor(
        private val source: CalendarDataSource,
        private val dao: CalendarDao,
        private val profiles: ProfileRepository,
        private val session: SessionRepository,
        private val clock: Clock,
        @ApplicationScope scope: CoroutineScope,
    ) {
        private val changeCount = MutableStateFlow(0L)

        /** Counts every refresh, so a screen that shows a range knows to read it again. */
        val changes: StateFlow<Long> = changeCount.asStateFlow()

        private val nextState = MutableStateFlow<NextTogether?>(null)

        /**
         * The next event flagged "We'll be together" (Home and the calendar's card). Null until fetched or when none.
         */
        val nextTogether: StateFlow<NextTogether?> = nextState.asStateFlow()

        private val upcomingState = MutableStateFlow<List<EventOccurrence>?>(null)

        /** The events from today on, for Home's "Coming up" (D-208). Null until fetched. */
        val upcoming: StateFlow<List<EventOccurrence>?> = upcomingState.asStateFlow()

        /** Every event the phone has, for the feed's Needs you rule (which is checked against the clock). */
        fun observeAnswerStates(): Flow<List<EventAnswerState>> =
            dao.observeAll().map { rows ->
                rows.map { it.toModel() }
            }

        init {
            scope.launch {
                session.state
                    .map { it is SessionState.SignedIn }
                    .distinctUntilChanged()
                    .collect { signedIn ->
                        if (!signedIn) {
                            nextState.value = null
                            upcomingState.value = null
                        }
                    }
            }
        }

        private fun me(): String? = (session.state.value as? SessionState.SignedIn)?.userId

        // One refresh at a time; calls that arrive while one runs wait for the next run, which covers them all.
        private val refreshLock = Mutex()
        private val refreshRequests = AtomicLong(0)
        private var refreshServed = 0L
        private var lastResult: Outcome<Unit> = Outcome.Success(Unit)

        /**
         * Fetches the event list and the next "together" event. A partner's change is an event; the sync actions call
         * this.
         */
        suspend fun refresh(): Outcome<Unit> {
            val ticket = refreshRequests.incrementAndGet()
            return refreshLock.withLock {
                if (refreshServed >= ticket) {
                    lastResult
                } else {
                    refreshServed = refreshRequests.get()
                    refreshOnce().also { lastResult = it }
                }
            }
        }

        private var lastForegroundRefresh: Instant? = null

        /**
         * The app came to the foreground (H2): the "together" event may have changed or ended meanwhile. At most once a
         * minute.
         */
        suspend fun refreshOnForeground() {
            val now = clock.now()
            val last = lastForegroundRefresh
            if (last != null && Duration.between(last, now) < FOREGROUND_REFRESH_GAP) return
            lastForegroundRefresh = now
            refresh()
        }

        private suspend fun refreshOnce(): Outcome<Unit> {
            val user = me() ?: return Outcome.Failure(FloveError.Unauthorized)
            return when (val fetched = fetchLists()) {
                is Outcome.Failure -> fetched
                is Outcome.Success -> store(user, fetched.value)
            }
        }

        /** What a refresh reads: the answer states, the next "together" event and the events ahead. */
        private suspend fun fetchLists(): Outcome<Fetched> =
            runCatchingFlove {
                // A day of slack on the left: the couple's today may still be yesterday in UTC.
                val from =
                    clock
                        .now()
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()
                        .minusDays(1)
                Fetched(
                    states = source.answerStates(),
                    next = source.nextTogether(),
                    upcoming = source.occurrences(from, from.plusDays(HOME_RANGE_DAYS)),
                )
            }

        /** Stores the answer states while I am still signed in as [user], then shows the next event. */
        private suspend fun store(
            user: String,
            fetched: Fetched,
        ): Outcome<Unit> {
            val written =
                dao.replaceAllIf(
                    stillCurrent = { me() == user },
                    rows = fetched.states.map { it.toEntity() },
                    next = fetched.next?.toEntity(user),
                )
            if (!written) return Outcome.Failure(FloveError.Unauthorized)
            nextState.value = fetched.next
            upcomingState.value = fetched.upcoming
            changeCount.value = changeCount.value + 1
            return Outcome.Success(Unit)
        }

        private class Fetched(
            val states: List<EventAnswerState>,
            val next: NextTogether?,
            val upcoming: List<EventOccurrence>,
        )

        /** The events that happen between [from] and [to] (inclusive, the couple's days), with each side's answer. */
        suspend fun occurrences(
            from: LocalDate,
            to: LocalDate,
        ): Outcome<List<EventOccurrence>> = runCatchingFlove { source.occurrences(from, to) }

        /** One event in full, for the editor and the detail screen. */
        suspend fun event(id: String): Outcome<EventSnapshot> = runCatchingFlove { source.event(id) }

        suspend fun create(draft: EventDraft): Outcome<String> = write { source.create(draft) }

        suspend fun update(
            id: String,
            draft: EventDraft,
        ): Outcome<Unit> = write { source.update(id, draft) }

        suspend fun delete(id: String): Outcome<Unit> = write { source.delete(id) }

        suspend fun respond(
            id: String,
            answer: EventAnswer,
        ): Outcome<Unit> = write { source.respond(id, answer) }

        suspend fun setHidden(
            id: String,
            hidden: Boolean,
        ): Outcome<Unit> = write { source.setHidden(id, hidden) }

        suspend fun hiddenEvents(): Outcome<List<HiddenEvent>> = runCatchingFlove { source.hiddenEvents() }

        /** My birthday (null clears it). The birthday event appears for both of us, and my profile is fetched again. */
        suspend fun setBirthday(day: LocalDate?): Outcome<Unit> {
            val result = runCatchingFlove { source.setBirthday(day) }
            profiles.refreshMe()
            refresh()
            return result
        }

        private suspend fun <T> write(block: suspend () -> T): Outcome<T> {
            val result = runCatchingFlove { block() }
            refresh()
            return result
        }
    }

private val FOREGROUND_REFRESH_GAP: Duration = Duration.ofMinutes(1)

/** A calendar change arrived (created, updated, answered, deleted, hidden): the event list is fetched again. */
@Singleton
class CalendarSyncAction
    @Inject
    constructor(
        private val calendar: CalendarRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            calendar.refresh()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class CalendarSyncModule {
    @Binds
    @IntoMap
    @StringKey("event_created")
    abstract fun created(impl: CalendarSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("event_updated")
    abstract fun updated(impl: CalendarSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("event_response")
    abstract fun responded(impl: CalendarSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("event_changed")
    abstract fun changed(impl: CalendarSyncAction): SyncAction
}
