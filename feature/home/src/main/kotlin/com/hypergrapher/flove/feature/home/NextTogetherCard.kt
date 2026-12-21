package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.model.calendar.TogetherCountdowns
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
import java.time.ZoneId
import javax.inject.Inject

/** The next "together" event with its countdown, for the Home card (docs/design/04-screens.md, Home 5). */
data class NextTogetherUiState(
    val next: NextTogether? = null,
    val countdown: TogetherCountdown? = null,
)

/** Reads the calendar's next "together" event and counts it down (30-second ticks, D-188). */
@HiltViewModel
class NextTogetherViewModel
    @Inject
    constructor(
        private val calendar: CalendarRepository,
        couples: CoupleRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val zone: Flow<ZoneId> =
            couples.observe().map { snapshot -> CoupleDay.zoneOf(snapshot?.couple?.timezone) }

        private val ticks: Flow<Instant> =
            flow {
                while (true) {
                    emit(clock.now())
                    delay(TICK_MILLIS)
                }
            }

        /** The event a refresh was already asked for after it ended. */
        private var refreshedFor: NextTogether? = null

        val state: StateFlow<NextTogetherUiState> =
            combine(calendar.nextTogether, zone, ticks) { next, zone, now -> Triple(next, zone, now) }
                .onEach { (next, zone, now) -> refreshWhenOver(next, zone, now) }
                .map { (next, zone, now) ->
                    // H2: an event that has ended is off the card before the next one is here.
                    val shown = next?.takeUnless { it.isOver(now, zone) }
                    NextTogetherUiState(
                        next = shown,
                        countdown = shown?.let { TogetherCountdowns.of(it.startsAt, now, zone, it.allDay) },
                    )
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), NextTogetherUiState())

        init {
            // The Home card reads the server's answer; a refresh also brings the Needs you rule up to date.
            viewModelScope.launch { calendar.refresh() }
        }

        private fun refreshWhenOver(
            next: NextTogether?,
            zone: ZoneId,
            now: Instant,
        ) {
            if (next == null || next == refreshedFor || !next.isOver(now, zone)) return
            refreshedFor = next
            viewModelScope.launch { calendar.refresh() }
        }

        private companion object {
            const val TICK_MILLIS = 30_000L
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }

/** The Home card, shown only when an event is flagged "We'll be together": "Next together: 15 min" and its title. */
@Composable
fun NextTogetherCard(
    state: NextTogetherUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val next = state.next ?: return
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    FloveCard(modifier = modifier.fillMaxWidth(), variant = FloveCardVariant.Indigo, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().padding(spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            IconTile(icon = FloveIcons.CalendarHeart, tint = ActivityType.Calendar.color)
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_next_together),
                    style = FloveTheme.type.eyebrow,
                    color = ActivityType.Calendar.color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = countdownText(state.countdown),
                    style = FloveTheme.type.heading,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = next.title,
                    style = FloveTheme.type.small,
                    color = colors.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(imageVector = FloveIcons.ChevronRight, contentDescription = null, tint = colors.text3)
        }
    }
}

/** The countdown in the short form the card uses: "15 min", "3 h", "2 d" or "Today!". */
@Composable
private fun countdownText(countdown: TogetherCountdown?): String =
    when (countdown) {
        null, TogetherCountdown.Today -> stringResource(R.string.home_countdown_today)
        TogetherCountdown.Tomorrow -> stringResource(R.string.home_countdown_tomorrow)
        is TogetherCountdown.Days -> stringResource(R.string.home_countdown_days, countdown.days)
        is TogetherCountdown.Hours -> stringResource(R.string.home_countdown_hours, countdown.hours)
        is TogetherCountdown.Minutes -> stringResource(R.string.home_countdown_minutes, countdown.minutes)
    }

/**
 * The view model for the card, read by the Home route. The card itself is a plain composable, so tests need no Hilt.
 */
@Composable
fun rememberNextTogether(): NextTogetherUiState {
    val viewModel: NextTogetherViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    return state
}
