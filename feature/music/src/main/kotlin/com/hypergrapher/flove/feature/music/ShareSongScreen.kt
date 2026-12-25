package com.hypergrapher.flove.feature.music

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.OptionRow
import com.hypergrapher.flove.core.designsystem.SongCover
import com.hypergrapher.flove.core.designsystem.SongRow
import com.hypergrapher.flove.core.designsystem.Turntable
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.designsystem.rememberSongTone
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.music.SongPlace
import com.hypergrapher.flove.core.model.music.SongRules
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.ui.songs.LocalSongPicker
import com.hypergrapher.flove.core.ui.songs.SongApps
import com.hypergrapher.flove.core.ui.songs.label
import com.hypergrapher.flove.core.ui.songs.songArt
import com.hypergrapher.flove.core.ui.songs.unnamed

/** What the share sheet does. */
data class ShareSongActions(
    val onClose: () -> Unit = {},
    val onOpenApp: (SongService) -> Unit = {},
    val onLink: (String) -> Unit = {},
    val onRetryOpening: () -> Unit = {},
    /** The search, where the server has it. */
    val onSearch: (() -> Unit)? = null,
    val onTitle: (String) -> Unit = {},
    val onArtist: (String) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onPlace: (SongPlace) -> Unit = {},
    val onSend: () -> Unit = {},
)

/** The share sheet over a page with the song's cover (docs/design/14-music.md 5.1). */
@Composable
fun ShareSongRoute(
    text: String?,
    subject: String?,
    moment: Boolean,
    onBack: () -> Unit,
    onSent: (SongPlace) -> Unit,
    viewModel: ShareSongViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.start(text, subject, moment) }
    ShareBackdrop(state)
    val picker = LocalSongPicker.current
    var searching by rememberSaveable { mutableStateOf(false) }
    if (searching) {
        picker.Find(
            onPick = {
                searching = false
                viewModel.open(it.ref.url, it.name)
            },
            onDismiss = { searching = false },
        )
        // a sheet lies over every page, the search's too
        return
    }
    FloveBottomSheet(onDismiss = onBack, accent = ActivityType.Music.color) {
        ShareSongContent(
            state,
            ShareSongActions(
                onClose = onBack,
                onOpenApp = { SongApps.launch(context, it) },
                onLink = { viewModel.open(it) },
                onRetryOpening = viewModel::retryOpening,
                onSearch = { searching = true }.takeIf { picker.canSearch },
                onTitle = viewModel::setTitle,
                onArtist = viewModel::setArtist,
                onNote = viewModel::setNote,
                onPlace = viewModel::setPlace,
                onSend = { viewModel.send(onSent) },
            ),
            Modifier.imePadding().verticalScroll(rememberScrollState()),
        )
    }
}

/** What lies under the sheet: the song, large. */
@Composable
internal fun ShareBackdrop(
    state: ShareSongUi,
    modifier: Modifier = Modifier,
) {
    val colors = FloveTheme.colors
    val art = state.ref?.let { songArt(it, state.track) }
    val glow = if (art == null) colors.violet else rememberSongTone(art)
    Box(
        modifier
            .fillMaxSize()
            .background(colors.bg)
            .headerGlow(glow, glow)
            .statusBarsPadding()
            .padding(top = FloveTheme.spacing.s10),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (art != null) SongCover(art, size = FloveTheme.sizes.songCover)
    }
}

/** One of the sheet's four faces. */
@Composable
fun ShareSongContent(
    state: ShareSongUi,
    actions: ShareSongActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
        when (state.step) {
            ShareStep.Pick -> PickSong(actions)
            ShareStep.Opening -> OpeningLink(state, actions)
            ShareStep.Bad -> WrongLink(actions)
            ShareStep.Song -> SendSong(state, actions)
        }
    }
}

@Composable
internal fun SheetTitle(
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
    Text(title, style = FloveTheme.type.title, color = FloveTheme.colors.text)
    if (body != null) Text(body, style = FloveTheme.type.small, color = FloveTheme.colors.text2)
}

@Composable
private fun PickSong(actions: ShareSongActions) {
    val spacing = FloveTheme.spacing
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
        SheetTitle(
            stringResource(R.string.share_pick_title),
            stringResource(R.string.share_pick_body),
            Modifier.weight(1f),
        )
        Turntable(size = FloveTheme.sizes.songCoverCard)
    }
    actions.onSearch?.let {
        FloveButton(
            stringResource(R.string.search_title),
            it,
            Modifier.fillMaxWidth(),
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.Search,
        )
    }
    SheetSteps(
        listOf(
            stringResource(R.string.share_pick_step1) to stringResource(R.string.share_pick_step1_text),
            stringResource(R.string.share_pick_step2) to stringResource(R.string.share_pick_step2_text),
        ),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
        SongService.entries.forEach { service ->
            FloveButton(
                service.label(),
                { actions.onOpenApp(service) },
                Modifier.weight(1f),
                variant = FloveButtonVariant.Tonal,
            )
        }
    }
    PasteLink(actions.onLink)
}

/** The clipboard is read only when the paste button is tapped. */
@Composable
internal fun PasteLink(onLink: (String) -> Unit) {
    val context = LocalContext.current
    var link by rememberSaveable { mutableStateOf("") }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        FloveTextField(
            value = link,
            onValueChange = { link = it },
            label = stringResource(R.string.share_paste_label),
            placeholder = "https://",
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
            keyboardActions = KeyboardActions(onGo = { if (link.isNotBlank()) onLink(link) }),
            modifier = Modifier.weight(1f),
        )
        if (link.isBlank()) {
            FloveIconButton(
                FloveIcons.ClipboardPaste,
                stringResource(R.string.share_paste_cd),
                onClick = {
                    clipboardText(context)?.let {
                        link = it
                        onLink(it)
                    }
                },
                filled = true,
            )
        } else {
            FloveIconButton(
                FloveIcons.ArrowRight,
                stringResource(R.string.share_paste_go_cd),
                onClick = { onLink(link) },
                filled = true,
            )
        }
    }
}

private fun clipboardText(context: Context): String? =
    context
        .getSystemService(ClipboardManager::class.java)
        ?.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
        ?.takeIf { it.isNotBlank() }

@Composable
private fun OpeningLink(
    state: ShareSongUi,
    actions: ShareSongActions,
) {
    SheetTitle(
        stringResource(R.string.share_title),
        stringResource(if (state.error == null) R.string.share_opening else state.error.text()),
    )
    FloveButton(
        stringResource(R.string.share_retry),
        actions.onRetryOpening,
        Modifier.fillMaxWidth(),
        loading = state.error == null,
    )
}

@Composable
private fun WrongLink(actions: ShareSongActions) {
    SheetTitle(stringResource(R.string.share_bad_title), stringResource(R.string.share_bad_body))
    PasteLink(actions.onLink)
    FloveButton(
        stringResource(R.string.share_close),
        actions.onClose,
        Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Tonal,
    )
}

@Composable
private fun SendSong(
    state: ShareSongUi,
    actions: ShareSongActions,
) {
    val ref = state.ref ?: return
    val partner = state.people.partnerName
    if (state.needsName) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
        ) {
            SongCover(songArt(ref, null), size = FloveTheme.sizes.sceneSmall)
            SheetTitle(ref.service.unnamed(), stringResource(R.string.share_typed_body), Modifier.weight(1f))
        }
        FloveTextField(
            state.title,
            actions.onTitle,
            stringResource(R.string.share_field_title),
            keyboardOptions = NameKeyboard,
        )
        FloveTextField(
            state.artist,
            actions.onArtist,
            stringResource(R.string.share_field_artist),
            keyboardOptions = NameKeyboard,
        )
    } else {
        SheetTitle(stringResource(R.string.share_title), null)
        SongRow(
            songArt(ref, state.track),
            state.track?.title ?: ref.service.unnamed(),
            artist = state.track?.artist ?: state.artist.takeIf { it.isNotBlank() },
            source =
                if (state.looking) {
                    stringResource(R.string.share_looking)
                } else {
                    stringResource(R.string.share_from, ref.service.label())
                },
        )
        if (state.track != null && state.track.artist == null) AddArtist(state.artist, actions.onArtist)
    }
    PlaceChoice(state, partner, actions.onPlace)
    FloveTextField(
        state.note,
        actions.onNote,
        stringResource(R.string.share_line, partner),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        singleLine = false,
    )
    if (state.note.length >= SongRules.NOTE_MAX - NOTE_WARN) {
        Text(
            "${state.note.length}/${SongRules.NOTE_MAX}",
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text3,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    state.error?.let { Text(stringResource(it.text()), style = FloveTheme.type.small, color = FloveTheme.colors.error) }
    FloveButton(
        if (state.error == null) stringResource(R.string.share_send, partner) else stringResource(R.string.share_retry),
        actions.onSend,
        Modifier.fillMaxWidth(),
        size = FloveButtonSize.Large,
        leadingIcon = FloveIcons.Send,
        loading = state.sending,
        enabled = state.canSend || state.sending,
    )
}

private const val NOTE_WARN = 40
internal val NameKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)

/** Without a key Spotify doesn't tell the artist: whoever knows can add it. */
@Composable
private fun AddArtist(
    artist: String,
    onArtist: (String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(artist.isNotBlank()) }
    if (open) {
        FloveTextField(
            artist,
            onArtist,
            stringResource(R.string.share_field_artist),
            keyboardOptions = NameKeyboard,
        )
    } else {
        FloveButton(
            stringResource(R.string.share_add_artist),
            { open = true },
            variant = FloveButtonVariant.Ghost,
            size = FloveButtonSize.Small,
            leadingIcon = FloveIcons.Plus,
        )
    }
}

@Composable
private fun PlaceChoice(
    state: ShareSongUi,
    partner: String,
    onPlace: (SongPlace) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        Text(stringResource(R.string.share_where), style = FloveTheme.type.label, color = FloveTheme.colors.text2)
        SongPlace.entries.forEach { place ->
            val text =
                when (place) {
                    SongPlace.Today -> {
                        if (state.pickedToday) {
                            stringResource(R.string.share_place_today_instead)
                        } else {
                            stringResource(R.string.share_place_today, partner)
                        }
                    }

                    SongPlace.Moment -> {
                        stringResource(R.string.share_place_moment)
                    }

                    SongPlace.OnlyOurs -> {
                        stringResource(R.string.share_place_ours)
                    }
                }
            OptionRow(text, selected = state.place == place, onClick = { onPlace(place) })
        }
    }
}

internal fun ShareError.text(): Int =
    when (this) {
        ShareError.Offline -> R.string.songs_error_offline
        ShareError.Limit -> R.string.songs_error_limit
        ShareError.Failed -> R.string.songs_error_failed
    }
