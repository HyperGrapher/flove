package com.hypergrapher.flove.feature.letters

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveDatePickerDialog
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTimeSheet
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.PhotoImage
import com.hypergrapher.flove.core.designsystem.PhotoRemoveButton
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.model.letters.LETTER_BODY_MAX
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterProblem
import com.hypergrapher.flove.core.model.music.NamedSong
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.PickSong
import com.hypergrapher.flove.core.ui.songs.art
import com.hypergrapher.flove.core.ui.songs.titleText
import java.time.LocalDate
import java.time.LocalTime

/** What the Writer does: the form, the pickers, sealing, and leaving. */
data class WriterActions(
    val onBack: () -> Unit,
    val onTitle: (String) -> Unit,
    val onBody: (String) -> Unit,
    val onDate: (LocalDate) -> Unit,
    val onTime: (Int) -> Unit,
    val onPickPhoto: () -> Unit,
    val onRemovePhoto: () -> Unit,
    val onOpenPremium: () -> Unit,
    val onSeal: () -> Unit,
    val onConfirmSeal: () -> Unit,
    val onConfirmDismiss: () -> Unit,
    val onLimitDismiss: () -> Unit,
    val onKeepSave: () -> Unit = {},
    val onKeepDismiss: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onDeleteConfirm: () -> Unit = {},
    val onDeleteDismiss: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onPickSong: () -> Unit = {},
    val onRemoveSong: () -> Unit = {},
)

/**
 * The Writer (docs/design/04-screens.md "WriteLetter"): a title, the letter, a date and time for date letters, an
 * optional photo (Premium), and the seal. Sealing asks once more, because a sealed letter cannot be edited.
 */
@Composable
fun LetterWriterRoute(
    occasion: String?,
    letterId: String?,
    onBack: () -> Unit,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LetterWriterViewModel =
        hiltViewModel<LetterWriterViewModel, LetterWriterViewModel.Factory>(key = "$occasion/$letterId") { factory ->
            factory.create(occasion, letterId)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.sealed, state.closed) {
        if (state.sealed || state.closed) onBack()
    }
    // Back with something typed asks "Keep this letter?" instead of throwing it away (M3)
    BackHandler(enabled = !state.sealed && !state.closed, onBack = viewModel::onBackTap)
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) viewModel.onPickPhoto(uri)
        }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    var pickingSong by rememberSaveable { mutableStateOf(false) }
    val actions =
        WriterActions(
            onBack = viewModel::onBackTap,
            onTitle = viewModel::onTitle,
            onBody = viewModel::onBody,
            onDate = viewModel::onDate,
            onTime = viewModel::onTime,
            onPickPhoto = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onRemovePhoto = viewModel::onRemovePhoto,
            onOpenPremium = onOpenPremium,
            onSeal = viewModel::onSealTap,
            onConfirmSeal = viewModel::onSealConfirm,
            onConfirmDismiss = viewModel::onConfirmDismiss,
            onLimitDismiss = viewModel::onLimitDismiss,
            onKeepSave = viewModel::onSaveDraft,
            onKeepDismiss = viewModel::onKeepDismiss,
            onDiscard = viewModel::onDiscard,
            onDelete = viewModel::onDeleteTap,
            onDeleteConfirm = viewModel::onDeleteConfirm,
            onDeleteDismiss = viewModel::onDeleteDismiss,
            onRetryLoad = viewModel::onRetryLoad,
            onPickSong = { pickingSong = true },
            onRemoveSong = { viewModel.onSong(null) },
        )
    WriterContent(
        state = state,
        actions = actions,
        modifier = modifier,
        onPickDate = { showDate = true },
        onPickTime = { showTime = true },
    )
    if (showDate) {
        FloveDatePickerDialog(
            initial = state.date ?: LocalDate.now().plusDays(1),
            minDate = LocalDate.now(),
            onPicked = {
                viewModel.onDate(it)
                showDate = false
            },
            onDismiss = { showDate = false },
        )
    }
    if (showTime) {
        FloveTimeSheet(
            initialMinutes = state.timeMinutes ?: DEFAULT_TIME_MINUTES,
            confirmText = stringResource(R.string.letters_done),
            onConfirm = {
                viewModel.onTime(it)
                showTime = false
            },
            onDismiss = { showTime = false },
        )
    }
    PickSong(pickingSong, viewModel::onSong, onClose = { pickingSong = false })
    if (state.confirming) SealConfirmSheet(state.partnerName, actions)
    if (state.limitReached) LimitSheet(actions)
    if (state.askKeep) KeepSheet(state.canSaveDraft, actions)
    if (state.askDelete) DeleteSheet(actions)
}

/** The Writer without its view model: the form, the pills for date, time and photo, and the seal button. */
@Composable
fun WriterContent(
    state: WriterUiState,
    actions: WriterActions,
    modifier: Modifier = Modifier,
    onPickDate: () -> Unit = {},
    onPickTime: () -> Unit = {},
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val occasion = state.occasion ?: LetterOccasion.Anytime
    Column(modifier.fillMaxSize().background(colors.bg).imePadding()) {
        FloveTopBar(
            title = stringResource(R.string.letters_write),
            subtitle = occasion.writerLine(),
            onBack = actions.onBack,
        )
        if (state.loadFailed) {
            LoadFailed(actions.onRetryLoad)
            return@Column
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screen),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            FloveTextField(
                value = state.title,
                onValueChange = actions.onTitle,
                label = stringResource(R.string.letters_writer_title_field),
                placeholder = stringResource(R.string.letters_writer_title_hint),
                singleLine = false,
                error = problemText(state, LetterProblem.TitleEmpty, LetterProblem.TitleTooLong),
            )
            FloveTextArea(
                value = state.body,
                onValueChange = actions.onBody,
                label = stringResource(R.string.letters_writer_body_field),
                placeholder = stringResource(R.string.letters_writer_body_hint, state.partnerName),
                maxLength = LETTER_BODY_MAX,
                error = problemText(state, LetterProblem.BodyEmpty, LetterProblem.BodyTooLong),
            )
            if (occasion.needsDate) {
                DateTimeRow(state, onPickDate, onPickTime)
            }
            val song = state.song.shown(LocalSongBook.current::song)
            if (song != null) SealedSong(song, actions.onRemoveSong)
            PhotoRow(state, actions, hasSong = song != null)
            problemText(state, LetterProblem.PhotoNeedsPremium)?.let {
                Text(it, style = FloveTheme.type.small, color = colors.error)
            }
            WriterErrorLine(state.error, actions)
            if (state.isDraft) {
                FloveButton(
                    text = stringResource(R.string.letters_delete_draft),
                    onClick = actions.onDelete,
                    variant = FloveButtonVariant.Ghost,
                    leadingIcon = FloveIcons.Trash2,
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        FloveButton(
            text = stringResource(R.string.letters_seal),
            onClick = actions.onSeal,
            variant = FloveButtonVariant.Premium,
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.Lock,
            loading = state.sealing,
            enabled = !state.busy && !state.loading,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.screen, vertical = spacing.s4),
        )
    }
}

/** Why a seal, a save or a delete failed (H2, L4): the text, and the way to Premium when that is what is missing. */
@Composable
private fun WriterErrorLine(
    error: WriterError?,
    actions: WriterActions,
) {
    val message =
        when (error) {
            null -> return
            WriterError.Seal -> R.string.letters_error_seal
            WriterError.Photo -> R.string.letters_error_photo
            WriterError.Date -> R.string.letters_error_date
            WriterError.Premium -> R.string.letters_error_photo_premium
            WriterError.Save -> R.string.letters_error_save
            WriterError.Delete -> R.string.letters_error_delete
        }
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        Text(stringResource(message), style = FloveTheme.type.small, color = FloveTheme.colors.error)
        if (error == WriterError.Premium) {
            FlovePill(
                text = stringResource(R.string.letters_premium),
                tone = FlovePillTone.Premium,
                icon = FloveIcons.Crown,
                onClick = actions.onOpenPremium,
            )
        }
    }
}

/** The draft or its text could not be read: nothing is editable (it would overwrite the draft), only Try again (L6). */
@Composable
private fun LoadFailed(onRetry: () -> Unit) {
    val spacing = FloveTheme.spacing
    Column(
        Modifier.fillMaxWidth().padding(spacing.screen),
        verticalArrangement = Arrangement.spacedBy(spacing.s4),
    ) {
        Text(
            stringResource(R.string.letters_view_load_error),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
        )
        FloveButton(
            text = stringResource(R.string.letters_retry),
            onClick = onRetry,
            variant = FloveButtonVariant.Tonal,
        )
    }
}

/** Back with something typed: keep it as a draft or throw it away (M3). Save needs a title and a text. */
@Composable
internal fun KeepSheet(
    canSave: Boolean,
    actions: WriterActions,
) {
    FloveBottomSheet(onDismiss = actions.onKeepDismiss) {
        KeepContent(canSave, onSave = actions.onKeepSave, onDiscard = actions.onDiscard)
    }
}

/** The keep sheet without the sheet. */
@Composable
internal fun ColumnScope.KeepContent(
    canSave: Boolean,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    Text(stringResource(R.string.letters_keep_title), style = FloveTheme.type.heading, color = FloveTheme.colors.text)
    Text(
        stringResource(if (canSave) R.string.letters_keep_body else R.string.letters_keep_body_incomplete),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
        modifier = Modifier.padding(top = spacing.s2),
    )
    if (canSave) {
        FloveButton(
            text = stringResource(R.string.letters_keep_save),
            onClick = onSave,
            leadingIcon = FloveIcons.Lock,
            modifier = Modifier.fillMaxWidth().padding(top = spacing.s5),
        )
    }
    FloveButton(
        text = stringResource(R.string.letters_keep_discard),
        onClick = onDiscard,
        variant = FloveButtonVariant.Ghost,
        modifier = Modifier.fillMaxWidth().padding(top = spacing.s2),
    )
}

/** "Delete draft": the text and the photo are gone for good, so it asks first (M8). */
@Composable
internal fun DeleteSheet(actions: WriterActions) {
    FloveBottomSheet(onDismiss = actions.onDeleteDismiss) {
        DeleteContent(onDelete = actions.onDeleteConfirm, onKeep = actions.onDeleteDismiss)
    }
}

/** The delete confirmation without the sheet. */
@Composable
internal fun ColumnScope.DeleteContent(
    onDelete: () -> Unit,
    onKeep: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    Text(stringResource(R.string.letters_delete_title), style = FloveTheme.type.heading, color = FloveTheme.colors.text)
    Text(
        stringResource(R.string.letters_delete_body),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
        modifier = Modifier.padding(top = spacing.s2),
    )
    FloveButton(
        text = stringResource(R.string.letters_delete_confirm),
        onClick = onDelete,
        variant = FloveButtonVariant.Danger,
        leadingIcon = FloveIcons.Trash2,
        modifier = Modifier.fillMaxWidth().padding(top = spacing.s5),
    )
    FloveButton(
        text = stringResource(R.string.letters_delete_keep),
        onClick = onKeep,
        variant = FloveButtonVariant.Ghost,
        modifier = Modifier.fillMaxWidth().padding(top = spacing.s2),
    )
}

@Composable
private fun DateTimeRow(
    state: WriterUiState,
    onPickDate: () -> Unit,
    onPickTime: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        Text(
            stringResource(R.string.letters_writer_opens),
            style = FloveTheme.type.eyebrow,
            color = FloveTheme.colors.text3,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
            FlovePill(
                text = state.date?.let(::formatDay) ?: stringResource(R.string.letters_pick_date),
                icon = FloveIcons.Calendar,
                onClick = onPickDate,
            )
            FlovePill(
                text = phoneTime(timeOf(state)),
                icon = FloveIcons.Clock,
                onClick = onPickTime,
            )
        }
        val problem = problemText(state, LetterProblem.DateMissing, LetterProblem.DateInPast)
        if (problem != null) {
            Text(problem, style = FloveTheme.type.small, color = FloveTheme.colors.error)
        }
    }
}

@Composable
private fun PhotoRow(
    state: WriterUiState,
    actions: WriterActions,
    hasSong: Boolean,
) {
    val spacing = FloveTheme.spacing
    val model = state.photoUri ?: state.photoUrl
    if (model != null) {
        Box(Modifier.fillMaxWidth().aspectRatio(PHOTO_ASPECT).clip(RoundedCornerShape(FloveTheme.radii.lg))) {
            PhotoImage(
                model = model,
                cacheKey = model.toString(),
                contentDescription = stringResource(R.string.letters_photo_desc),
                modifier = Modifier.fillMaxSize(),
            )
            PhotoRemoveButton(
                contentDescription = stringResource(R.string.letters_remove_photo),
                onClick = actions.onRemovePhoto,
                modifier = Modifier.align(Alignment.TopEnd).padding(spacing.s2),
            )
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.s2),
        verticalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        FlovePill(
            text = stringResource(if (hasSong) R.string.letters_change_song else R.string.letters_add_song),
            icon = FloveIcons.Music,
            onClick = actions.onPickSong,
        )
        if (model == null) {
            FlovePill(
                text = stringResource(R.string.letters_add_photo),
                icon = FloveIcons.Image,
                onClick = if (state.premium) actions.onPickPhoto else actions.onOpenPremium,
            )
            if (!state.premium) {
                FlovePill(
                    text = stringResource(R.string.letters_premium),
                    tone = FlovePillTone.Premium,
                    icon = FloveIcons.Crown,
                    onClick = actions.onOpenPremium,
                )
            }
        }
    }
}

/** The song that waits in the envelope with the letter, in the light of the seal. */
@Composable
private fun SealedSong(
    song: NamedSong,
    onRemove: () -> Unit,
) = SongRow(
    song.art,
    song.titleText(),
    artist = song.artist,
    source = stringResource(R.string.letters_song_sealed),
    edge = FloveTheme.colors.peach,
    end = { FloveIconButton(FloveIcons.X, stringResource(R.string.letters_remove_song), onRemove) },
)

@Composable
internal fun SealConfirmSheet(
    partnerName: String,
    actions: WriterActions,
) {
    FloveBottomSheet(onDismiss = actions.onConfirmDismiss) {
        SealConfirmContent(partnerName, onConfirm = actions.onConfirmSeal, onBack = actions.onConfirmDismiss)
    }
}

/** The seal confirmation without the sheet: a sealed letter cannot be edited, so it asks once more. */
@Composable
internal fun ColumnScope.SealConfirmContent(
    partnerName: String,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    Text(
        stringResource(R.string.letters_seal_confirm_title),
        style = FloveTheme.type.heading,
        color = FloveTheme.colors.text,
    )
    Text(
        stringResource(R.string.letters_seal_confirm_body, partnerName),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
        modifier = Modifier.padding(top = spacing.s2),
    )
    FloveButton(
        text = stringResource(R.string.letters_seal_confirm_action),
        onClick = onConfirm,
        variant = FloveButtonVariant.Premium,
        leadingIcon = FloveIcons.Lock,
        modifier = Modifier.fillMaxWidth().padding(top = spacing.s5),
    )
    FloveButton(
        text = stringResource(R.string.letters_seal_confirm_back),
        onClick = onBack,
        variant = FloveButtonVariant.Ghost,
        modifier = Modifier.fillMaxWidth().padding(top = spacing.s2),
    )
}

/** Free couples may have three letters the partner has not opened: the limit, and Premium as the way past it. */
@Composable
internal fun LimitSheet(actions: WriterActions) {
    FloveBottomSheet(onDismiss = actions.onLimitDismiss) {
        LimitContent(
            onPremium = {
                actions.onLimitDismiss()
                actions.onOpenPremium()
            },
            onNotNow = actions.onLimitDismiss,
        )
    }
}

/** The limit sheet without the sheet. */
@Composable
internal fun ColumnScope.LimitContent(
    onPremium: () -> Unit,
    onNotNow: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    Text(stringResource(R.string.letters_limit_title), style = FloveTheme.type.heading, color = FloveTheme.colors.text)
    Text(
        stringResource(R.string.letters_limit_body),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
        modifier = Modifier.padding(top = spacing.s2),
    )
    FloveButton(
        text = stringResource(R.string.letters_limit_premium),
        onClick = onPremium,
        variant = FloveButtonVariant.Premium,
        leadingIcon = FloveIcons.Crown,
        modifier = Modifier.fillMaxWidth().padding(top = spacing.s5),
    )
    FloveButton(
        text = stringResource(R.string.letters_limit_not_now),
        onClick = onNotNow,
        variant = FloveButtonVariant.Ghost,
        modifier = Modifier.fillMaxWidth().padding(top = spacing.s2),
    )
}

/** The first problem among [keys] as the text to show under its field, or null. */
@Composable
private fun problemText(
    state: WriterUiState,
    vararg keys: LetterProblem,
): String? {
    if (!state.showProblems) return null
    val found = keys.firstOrNull { it in state.problems } ?: return null
    return stringResource(
        when (found) {
            LetterProblem.TitleEmpty -> R.string.letters_error_title_empty
            LetterProblem.TitleTooLong -> R.string.letters_error_title_long
            LetterProblem.BodyEmpty -> R.string.letters_error_body_empty
            LetterProblem.BodyTooLong -> R.string.letters_error_body_long
            LetterProblem.DateMissing, LetterProblem.DateInPast -> R.string.letters_error_date
            LetterProblem.PhotoNeedsPremium -> R.string.letters_error_photo_premium
        },
    )
}

/** The picked time of day, or the default of a date letter. */
private fun timeOf(state: WriterUiState): LocalTime {
    val minutes = state.timeMinutes ?: DEFAULT_TIME_MINUTES
    return LocalTime.of(minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
}

private const val PHOTO_ASPECT = 4f / 3f
private const val MINUTES_PER_HOUR = 60
