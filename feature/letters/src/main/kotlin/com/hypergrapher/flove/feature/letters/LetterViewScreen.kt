package com.hypergrapher.flove.feature.letters

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.LetterEnvelope
import com.hypergrapher.flove.core.designsystem.LockedStrip
import com.hypergrapher.flove.core.designsystem.PhotoImage
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.ThreadBubble
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.MomentSongCard
import com.hypergrapher.flove.core.ui.songs.SongWithMoment

/** What the letter view does. */
data class LetterViewActions(
    val onBack: () -> Unit,
    val onOpen: () -> Unit,
    val onDraft: (String) -> Unit,
    val onSend: () -> Unit,
    val onRetry: () -> Unit,
)

/**
 * One letter (docs/design/04-screens.md "Letter"): the envelope, then the text, the photo and the thread once it is
 * open. A sealed letter shows that it is still sealed and that the text stays on the server until it is due.
 */
@Composable
fun LetterViewRoute(
    letterId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LetterViewModel =
        hiltViewModel<LetterViewModel, LetterViewModel.Factory>(key = letterId) { factory ->
            factory.create(letterId)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    LetterViewContent(
        state = state,
        actions =
            LetterViewActions(
                onBack = onBack,
                onOpen = viewModel::onOpen,
                onDraft = viewModel::onDraft,
                onSend = viewModel::onSend,
                onRetry = viewModel::retry,
            ),
        modifier = modifier,
    )
}

/** The letter view without its view model. */
@Composable
fun LetterViewContent(
    state: LetterViewUiState,
    actions: LetterViewActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .background(colors.bg)
            .imePadding()
            .navigationBarsPadding(),
    ) {
        FloveTopBar(title = stringResource(R.string.letters_title), onBack = actions.onBack)
        val letter = state.letter
        if (letter == null) {
            // L5: nothing is shown until the list has been fetched once; a letter that is still missing then is gone
            if (state.refreshed) {
                EmptyState(
                    title = stringResource(R.string.letters_view_not_found_title),
                    body = stringResource(R.string.letters_view_not_found_body),
                    modifier = Modifier.padding(top = spacing.s6),
                    image = { SceneArt(Scene.Envelope, size = FloveTheme.sizes.sceneEmpty) },
                )
            }
            return@Column
        }
        val senderIsMe = letter.fromUser == state.myId
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screen)
                .padding(bottom = spacing.s6),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            LetterEnvelope(
                open = state.envelopeOpen,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = spacing.s4),
            )
            when {
                senderIsMe -> SenderPart(letter, state, actions)
                letter.isWaiting && !state.dueForMe -> SealedPart(letter, senderIsMe, state.partnerName)
                state.envelopeOpen -> OpenedPart(letter, senderIsMe, state, actions)
                else -> ReadyPart(letter, senderIsMe, state, actions)
            }
        }
    }
}

/**
 * My own letter (H4): what became of it (waiting, delivered and not opened, opened), my own text and photo, and the
 * thread once the partner has it. It never offers "Open": that is the receiver's.
 */
@Composable
private fun SenderPart(
    letter: Letter,
    state: LetterViewUiState,
    actions: LetterViewActions,
) {
    OpenedPart(
        letter,
        senderIsMe = true,
        state = state,
        actions = actions,
        showThread =
            letter.isReady || letter.isOpened,
    ) {
        WaitingDetail(
            letter,
            senderIsMe = true,
            viewer = state.myId.orEmpty(),
            partnerName = state.partnerName,
            now = state.now,
        )
        SenderStatus(letter, senderIsMe = true)
    }
}

/** A sealed letter: its title, when it opens, and the note that the text stays locked until then. */
@Composable
private fun SealedPart(
    letter: Letter,
    senderIsMe: Boolean,
    partnerName: String,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Text(
        letter.title,
        style = FloveTheme.type.heading,
        color = colors.text,
        modifier = Modifier.padding(top = spacing.s2),
    )
    Text(
        letterCaption(letter, senderIsMe, partnerName),
        style = FloveTheme.type.caption,
        color = colors.text3,
    )
    Text(
        stringResource(R.string.letters_view_sealed_title),
        style = FloveTheme.type.section,
        color = colors.text,
        modifier = Modifier.padding(top = spacing.s3),
    )
    LockedStrip(text = stringResource(R.string.letters_view_sealed_body))
}

/** A letter that is due but not opened yet: its eyebrow, title, and the Open button that turns the flap over. */
@Composable
private fun ReadyPart(
    letter: Letter,
    senderIsMe: Boolean,
    state: LetterViewUiState,
    actions: LetterViewActions,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Text(stringResource(R.string.letters_ready_eyebrow), style = FloveTheme.type.eyebrow, color = colors.peach)
    Text(
        letter.title,
        style = FloveTheme.type.heading,
        color = colors.text,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(letterCaption(letter, senderIsMe, state.partnerName), style = FloveTheme.type.caption, color = colors.text3)
    Text(stringResource(R.string.letters_view_tap_hint), style = FloveTheme.type.small, color = colors.text2)
    FloveButton(
        text = stringResource(R.string.letters_view_open),
        onClick = actions.onOpen,
        modifier = Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Premium,
        size = FloveButtonSize.Large,
        leadingIcon = FloveIcons.MailOpen,
        loading = state.opening,
        enabled = !state.opening,
    )
    if (state.openFailed) {
        Text(stringResource(R.string.letters_view_open_error), style = FloveTheme.type.small, color = colors.error)
    }
}

/** An open letter: its title and sender, the text (fading in once it has loaded), the photo, and the thread. */
@Composable
private fun OpenedPart(
    letter: Letter,
    senderIsMe: Boolean,
    state: LetterViewUiState,
    actions: LetterViewActions,
    showThread: Boolean = true,
    status: @Composable () -> Unit = {},
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Text(letter.title, style = FloveTheme.type.heading, color = colors.text)
    Text(letterCaption(letter, senderIsMe, state.partnerName), style = FloveTheme.type.caption, color = colors.text3)
    status()
    val body = state.body
    AnimatedVisibility(visible = body != null, enter = fadeIn()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s4)) {
            if (body != null) {
                FloveCard(modifier = Modifier.fillMaxWidth()) {
                    Text(body.body, style = FloveTheme.type.reading, color = colors.text)
                }
            }
            LetterSong(letter, senderIsMe, state)
            state.photoUrl?.let { url ->
                PhotoImage(
                    model = url,
                    cacheKey = letter.id,
                    contentDescription = stringResource(R.string.letters_view_photo_desc),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(PHOTO_ASPECT)
                            .clip(RoundedCornerShape(FloveTheme.radii.lg)),
                )
            }
        }
    }
    if (state.loadFailed) {
        Text(stringResource(R.string.letters_view_load_error), style = FloveTheme.type.small, color = colors.error)
        FloveButton(
            text = stringResource(R.string.letters_retry),
            onClick = actions.onRetry,
            variant = FloveButtonVariant.Tonal,
            size = FloveButtonSize.Small,
        )
    }
    if (body != null && showThread) ThreadSection(state, actions)
}

/** The song that came with the letter. With the switch on it starts when the envelope opens. */
@Composable
private fun LetterSong(
    letter: Letter,
    senderIsMe: Boolean,
    state: LetterViewUiState,
) {
    val song = LocalSongBook.current.song(state.body?.songId) ?: return
    if (!senderIsMe && letter.isOpened) SongWithMoment(song)
    MomentSongCard(
        if (senderIsMe) {
            stringResource(R.string.letters_view_song_mine)
        } else {
            stringResource(
                R.string.letters_view_song,
                state.partnerName,
            ).uppercase(LocalConfiguration.current.locales[0])
        },
        song,
        Modifier.fillMaxWidth(),
        accent = FloveTheme.colors.peach,
    )
}

/** The thread under the letter: the messages both of us wrote, and a reply field at the bottom. */
@Composable
private fun ThreadSection(
    state: LetterViewUiState,
    actions: LetterViewActions,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    Text(
        stringResource(R.string.letters_view_thread_title),
        style = FloveTheme.type.section,
        color = colors.text,
        modifier = Modifier.padding(top = spacing.s3),
    )
    if (state.messages.isEmpty()) {
        Text(stringResource(R.string.letters_view_thread_empty), style = FloveTheme.type.small, color = colors.text3)
    }
    state.messages.forEach { ThreadBubble(it.body, mine = it.authorId == state.myId) }
    FloveTextField(
        value = state.draft,
        onValueChange = actions.onDraft,
        label = stringResource(R.string.letters_view_thread_hint),
    )
    if (state.sendFailed) {
        Text(stringResource(R.string.letters_view_send_error), style = FloveTheme.type.small, color = colors.error)
    }
    FloveButton(
        text = stringResource(R.string.letters_view_send),
        onClick = actions.onSend,
        modifier = Modifier.fillMaxWidth(),
        size = FloveButtonSize.Small,
        leadingIcon = FloveIcons.Send,
        enabled = state.draft.isNotBlank(),
        loading = state.sending,
    )
}

private const val PHOTO_ASPECT = 4f / 3f
