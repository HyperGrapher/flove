package com.hypergrapher.flove.feature.rituals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Mood
import com.hypergrapher.flove.core.designsystem.MoodGrid
import com.hypergrapher.flove.core.designsystem.moodOfKey
import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.rituals.MoodKeys
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

/** What the feeling sheet shows: my active feeling (null when I share none), busy while a call runs. */
data class FeelingUi(
    val partnerName: String = "",
    val mine: Feeling? = null,
    val busy: Boolean = false,
    val failed: Boolean = false,
)

@HiltViewModel
class FeelingViewModel
    @Inject
    constructor(
        private val rituals: RitualsRepository,
        profiles: ProfileRepository,
        clock: Clock,
    ) : ViewModel() {
        private val busy = MutableStateFlow(false)
        private val failed = MutableStateFlow(false)

        val state: StateFlow<FeelingUi> =
            combine(rituals.activeFeelings(clock), profiles.observePartner(), busy, failed) { feelings, partner, b, f ->
                FeelingUi(partner?.displayName.orEmpty(), feelings.mine, b, f)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FeelingUi())

        /** Shares [mood] at once (a new one replaces the old); [onDone] runs when the partner has it. */
        fun share(
            mood: Mood,
            onDone: () -> Unit,
        ) = run(onDone) { rituals.shareFeeling(MoodKeys.fromEnumName(mood.name)) }

        /** "Stop sharing": the feeling ends at once, without a notification. */
        fun stop(onDone: () -> Unit) = run(onDone) { rituals.stopSharing() }

        private fun run(
            onDone: () -> Unit,
            call: suspend () -> Outcome<*>,
        ) {
            if (busy.value) return
            viewModelScope.launch {
                busy.value = true
                failed.value = false
                val outcome = call()
                busy.value = false
                if (outcome is Outcome.Success) onDone() else failed.value = true
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }

/**
 * "How are you feeling?": one tap on a mood shares it with the partner at once and closes the sheet ([onShared] gets
 * the mood for the toast). It also holds "Stop sharing" while I share something.
 */
@Composable
fun FeelingSheet(
    onDismiss: () -> Unit,
    onShared: (Mood) -> Unit,
    viewModel: FeelingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FeelingSheetContent(
        state = state,
        onSelect = { mood -> viewModel.share(mood) { onShared(mood) } },
        onStop = { viewModel.stop(onDismiss) },
        onDismiss = onDismiss,
    )
}

/** The sheet without its view model, for screenshot tests. */
@Composable
fun FeelingSheetContent(
    state: FeelingUi,
    onSelect: (Mood) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val mine = state.mine
    FloveBottomSheet(onDismiss = onDismiss, accent = FloveTheme.colors.violet2) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = spacing.screen).padding(bottom = spacing.s6),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Text(stringResource(R.string.feeling_title), style = FloveTheme.type.heading, color = c.text)
            if (mine != null) {
                val label = moodOfKey(mine.mood)?.let { stringResource(it.label) }.orEmpty()
                val until =
                    TIME_FORMAT
                        .withLocale(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                        .format(mine.expiresAt.atZone(zone))
                Text(
                    stringResource(R.string.feeling_sharing, label, until),
                    style = FloveTheme.type.small,
                    color = c.text2,
                )
                FloveButton(
                    text = stringResource(R.string.feeling_stop),
                    onClick = onStop,
                    variant = FloveButtonVariant.Ghost,
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    stringResource(R.string.feeling_hint, state.partnerName),
                    style = FloveTheme.type.small,
                    color = c.text2,
                )
            }
            MoodGrid(
                selected = moodOfKey(mine?.mood),
                onSelect = { if (!state.busy) onSelect(it) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.failed) {
                Text(
                    stringResource(R.string.feeling_error),
                    style = FloveTheme.type.small,
                    color = c.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
