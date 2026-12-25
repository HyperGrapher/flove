package com.hypergrapher.flove.feature.songgames

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.data.HumRecording
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.GradientText
import com.hypergrapher.flove.core.designsystem.LiveWaveform
import com.hypergrapher.flove.core.designsystem.RecordButton
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.model.music.HumRules
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.partner
import com.hypergrapher.flove.core.ui.songs.HumLine
import com.hypergrapher.flove.core.ui.songs.PickSong
import com.hypergrapher.flove.core.ui.songs.timeText

private const val SECOND_MS = 1000

data class HumRecordActions(
    val onBack: () -> Unit = {},
    val onRecord: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onAgain: () -> Unit = {},
    val onListen: () -> Unit = {},
    val onFind: () -> Unit = {},
    val onType: ((HumWords) -> HumWords) -> Unit = {},
    val onSend: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onPremium: () -> Unit = {},
)

/** Record, name the song, send (mockups `hum-record`, `hum-title`). */
@Composable
internal fun HumRecordRoute(
    title: String?,
    artist: String?,
    routes: SongGameRoutes,
    viewModel: HumRecordViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var picking by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val recorded = state.recording is HumRecording.Done
    val mic =
        rememberMicPermission {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.record()
        }
    LaunchedEffect(Unit) { viewModel.start(title, artist) }
    LaunchedEffect(recorded) { if (recorded) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }
    BackHandler(enabled = recorded) { leaving = true }
    HumRecordContent(
        state,
        mic.granted,
        mic.denied,
        HumRecordActions(
            onBack = { if (recorded) leaving = true else routes.onBack() },
            onRecord = mic.record,
            onStop = viewModel::stop,
            onAgain = viewModel::again,
            onListen = viewModel::listen,
            onFind = { picking = true },
            onType = viewModel::type,
            onSend = { viewModel.send(routes.onSent) },
            onSettings = mic.openSettings,
            onPremium = routes.onPremium,
        ),
    )
    PickSong(picking, onPick = viewModel::choose, onClose = { picking = false })
    if (leaving) {
        FloveBottomSheet(onDismiss = { leaving = false }) {
            AskFirst(
                stringResource(R.string.record_leave_title),
                stringResource(R.string.record_leave_body),
                yes = stringResource(R.string.record_leave_yes),
                no = stringResource(R.string.record_leave_no),
                onYes = {
                    leaving = false
                    routes.onBack()
                },
                onNo = { leaving = false },
            )
        }
    }
}

@Composable
fun HumRecordContent(
    state: HumRecordUi,
    granted: Boolean,
    denied: Boolean,
    actions: HumRecordActions,
) {
    when (val recording = state.recording) {
        is HumRecording.Done -> NameTheSong(state, recording, actions)
        else -> Recorder(state, granted, denied, actions)
    }
}

@Composable
private fun Recorder(
    state: HumRecordUi,
    granted: Boolean,
    denied: Boolean,
    actions: HumRecordActions,
) = SongGamePage(
    stringResource(R.string.hum_title),
    actions.onBack,
    glow = FloveTheme.colors.rose.takeIf { state.recording is HumRecording.Running },
    // not centered: the button must stay under the finger when the note below it goes
) {
    val spacing = FloveTheme.spacing
    val running = state.recording as? HumRecording.Running
    val elapsed = running?.elapsedMs ?: 0
    val filled = elapsed / HumRules.MAX_MS.toFloat()
    val blocked = running == null && state.full
    Elapsed(elapsed, running != null)
    if (!denied) {
        LiveWaveform(
            running?.levels.orEmpty(),
            filled,
            Modifier.widthIn(max = FloveTheme.sizes.waveform).padding(vertical = spacing.s3),
        )
    }
    if (blocked) {
        LimitNote(state, actions.onPremium)
        return@SongGamePage
    }
    RecordButton(
        recording = running != null,
        contentDescription = stringResource(if (running != null) R.string.record_stop_cd else R.string.record_start_cd),
        onClick = if (running != null) actions.onStop else actions.onRecord,
        level = running?.levels?.lastOrNull() ?: 0,
        filled = filled,
    )
    Text(
        stringResource(if (running != null) R.string.record_stop else R.string.record_start),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
        textAlign = TextAlign.Center,
    )
    if (running == null) RecorderNote(state.recording as? HumRecording.Failed, granted, denied, actions.onSettings)
}

/** The seconds in large, and one sentence instead of ten for a screen reader. */
@Composable
private fun ColumnScope.Elapsed(
    elapsedMs: Int,
    running: Boolean,
) {
    val c = FloveTheme.colors
    val seconds = elapsedMs / SECOND_MS
    val spoken = pluralStringResource(R.plurals.record_running_cd, seconds, seconds)
    Column(
        Modifier.padding(top = FloveTheme.spacing.s5).clearAndSetSemantics { if (running) contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GradientText(
            timeText(elapsedMs.toLong()),
            style = FloveTheme.type.heroNumber,
            brush = Brush.verticalGradient(listOf(c.text, c.roseText)),
        )
        Text(stringResource(R.string.record_of), style = FloveTheme.type.small, color = c.text2)
    }
}

@Composable
private fun RecorderNote(
    failed: HumRecording.Failed?,
    granted: Boolean,
    denied: Boolean,
    onSettings: () -> Unit,
) {
    val c = FloveTheme.colors
    val said = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when {
        denied -> {
            KindNote(AnnotatedString(stringResource(R.string.record_denied)), FloveIcons.MicOff, said, c.peach)
            FloveButton(
                stringResource(R.string.record_open_settings),
                onSettings,
                variant = FloveButtonVariant.Tonal,
            )
        }

        failed != null -> {
            KindNote(
                AnnotatedString(
                    stringResource(if (failed.tooShort) R.string.record_short else R.string.record_failed),
                ),
                FloveIcons.Mic,
                said,
                c.peach,
            )
        }

        !granted -> {
            KindNote(AnnotatedString(stringResource(R.string.record_why)), FloveIcons.Lock)
        }
    }
}

@Composable
private fun ColumnScope.LimitNote(
    state: HumRecordUi,
    onPremium: () -> Unit,
) {
    val monday = state.week?.nextMonday ?: return
    Text(
        stringResource(R.string.hum_full, dayText(monday)),
        style = FloveTheme.type.body,
        color = FloveTheme.colors.text2,
        textAlign = TextAlign.Center,
    )
    FloveButton(
        stringResource(R.string.hum_no_limit),
        onPremium,
        variant = FloveButtonVariant.Premium,
        leadingIcon = FloveIcons.Crown,
    )
}

@Composable
private fun NameTheSong(
    state: HumRecordUi,
    recording: HumRecording.Done,
    actions: HumRecordActions,
) = SongGamePage(
    stringResource(R.string.hum_title),
    actions.onBack,
    subtitle = stringResource(R.string.record_almost),
    footer = { SendHum(state, actions) },
) {
    val spacing = FloveTheme.spacing
    val seconds = (recording.durationMs + SECOND_MS / 2) / SECOND_MS
    val spoken = pluralStringResource(R.plurals.record_done_cd, seconds, seconds)
    FloveCard(
        Modifier.fillMaxWidth().semantics {
            contentDescription = spoken
            liveRegion = LiveRegionMode.Polite
        },
        accent = FloveTheme.colors.rose,
    ) {
        HumLine(
            recording.peaks,
            recording.durationMs,
            state.playback.of(HumRecordViewModel.DRAFT),
            actions.onListen,
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        FloveButton(
            stringResource(R.string.record_again),
            actions.onAgain,
            variant = FloveButtonVariant.Ghost,
            size = FloveButtonSize.Small,
            leadingIcon = FloveIcons.RotateCcw,
        )
        FloveButton(
            stringResource(R.string.record_find),
            actions.onFind,
            variant = FloveButtonVariant.Tonal,
            size = FloveButtonSize.Small,
            leadingIcon = FloveIcons.Search,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s4)) {
        FloveTextField(
            state.words.title,
            { typed -> actions.onType { it.copy(title = typed) } },
            stringResource(R.string.record_song),
            keyboardOptions = nextWords,
        )
        FloveTextField(
            state.words.artist,
            { typed -> actions.onType { it.copy(artist = typed) } },
            stringResource(R.string.record_artist),
            keyboardOptions = nextWords,
        )
        FloveTextField(
            state.words.hint,
            { typed -> actions.onType { it.copy(hint = typed) } },
            stringResource(R.string.record_hint, state.people.partner),
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
    }
}

private val nextWords = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)

@Composable
private fun ColumnScope.SendHum(
    state: HumRecordUi,
    actions: HumRecordActions,
) {
    if (state.words.failed) ProblemText(stringResource(R.string.record_not_kept))
    if (state.full) {
        LimitNote(state, actions.onPremium)
        return
    }
    FloveButton(
        stringResource(R.string.record_send, state.people.partner),
        actions.onSend,
        Modifier.fillMaxWidth(),
        size = FloveButtonSize.Large,
        leadingIcon = FloveIcons.Send,
        enabled = state.canSend,
        loading = state.words.sending,
    )
    val week = state.week
    val limit = week?.limit
    if (limit != null) {
        Text(
            stringResource(R.string.record_count, week.used + state.pending + 1, limit),
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text3,
            textAlign = TextAlign.Center,
        )
    }
}
