package com.hypergrapher.flove.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.calendar.ComingUpBoard
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.model.calendar.TogetherCountdowns
import com.hypergrapher.flove.core.model.calendar.comingUpBoard
import com.hypergrapher.flove.core.model.feed.CoupleDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Home's "Coming up" (docs/design/04-screens.md, Home 5). */
data class ComingUpUiState(
    /** False until the calendar was read once: nothing is shown before that. */
    val loaded: Boolean = false,
    val board: ComingUpBoard = ComingUpBoard(),
    val countdown: TogetherCountdown? = null,
    val today: LocalDate = LocalDate.MIN,
    val zone: ZoneId = ZoneId.of("UTC"),
    val myId: String? = null,
)

/** Reads the calendar's events ahead and counts down to the next time together (30-second ticks, D-188). */
@HiltViewModel
class ComingUpViewModel
    @Inject
    constructor(
        private val calendar: CalendarRepository,
        couples: CoupleRepository,
        session: SessionRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val zone: Flow<ZoneId> =
            couples.observe().map { snapshot -> CoupleDay.zoneOf(snapshot?.couple?.timezone) }

        private val me: Flow<String?> = session.state.map { (it as? SessionState.SignedIn)?.userId }

        private val ticks: Flow<Instant> =
            flow {
                while (true) {
                    emit(clock.now())
                    delay(TICK_MILLIS)
                }
            }

        /** The event a refresh was already asked for after it ended. */
        private var refreshedFor: NextTogether? = null

        private val events = combine(calendar.nextTogether, calendar.upcoming) { next, upcoming -> next to upcoming }

        val state: StateFlow<ComingUpUiState> =
            combine(events, zone, me, ticks) { (next, upcoming), zone, me, now ->
                val board = comingUpBoard(next, upcoming.orEmpty(), now, zone)
                ComingUpUiState(
                    loaded = upcoming != null,
                    board = board,
                    countdown = board.main?.let { TogetherCountdowns.of(it.startsAt, now, zone, it.allDay) },
                    today = now.atZone(zone).toLocalDate(),
                    zone = zone,
                    myId = me,
                )
            }.onEach { refreshWhenOver(it.zone) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ComingUpUiState())

        init {
            // The card reads the server's answer; a refresh also brings the Needs you rule up to date.
            viewModelScope.launch { calendar.refresh() }
        }

        /** H2: an ended "together" event is off the card at once, and the next one is asked for. */
        private fun refreshWhenOver(zone: ZoneId) {
            val next = calendar.nextTogether.value ?: return
            if (next == refreshedFor || !next.isOver(clock.now(), zone)) return
            refreshedFor = next
            viewModelScope.launch { calendar.refresh() }
        }

        private companion object {
            const val TICK_MILLIS = 30_000L
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }

/** The section's state for the Home route. The section itself is a plain composable, so tests need no Hilt. */
@Composable
fun rememberComingUp(): ComingUpUiState {
    val viewModel: ComingUpViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    return state
}
