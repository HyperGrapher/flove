package com.hypergrapher.flove.feature.letters

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SegmentedControl
import com.hypergrapher.flove.core.model.letters.Countdown
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterCardState
import com.hypergrapher.flove.core.model.letters.LetterCountdowns
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import java.time.Instant

/** What the letters screen does. */
data class LettersActions(
    val onBack: () -> Unit,
    val onTab: (LettersTab) -> Unit,
    val onWrite: () -> Unit,
    val onOpenLetter: (Letter) -> Unit,
    val onDeleteDraft: (Letter) -> Unit = {},
)

/**
 * The Open When letters (docs/design/04-screens.md, 13-letters.html): "For you" and "From you", the trust line, and the
 * "Write a letter" button. Drafts open in the Writer; sealed and delivered letters open in the letter view.
 */
@Composable
fun LettersRoute(
    onBack: () -> Unit,
    onOpenLetter: (String) -> Unit,
    onOpenWriter: (occasion: String?, letterId: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LettersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    LettersContent(
        state = state,
        actions =
            LettersActions(
                onBack = onBack,
                onTab = viewModel::selectTab,
                onWrite = { sheetOpen = true },
                onOpenLetter = { letter ->
                    if (letter.isDraft) onOpenWriter(null, letter.id) else onOpenLetter(letter.id)
                },
                onDeleteDraft = { letter -> deleting = letter.id },
            ),
        modifier = modifier,
    )
    deleting?.let { id ->
        FloveBottomSheet(onDismiss = { deleting = null }) {
            DeleteContent(
                onDelete = {
                    viewModel.onDeleteDraft(id)
                    deleting = null
                },
                onKeep = { deleting = null },
            )
        }
    }
    if (sheetOpen) {
        LetterOccasionSheet(
            onPick = { occasion ->
                sheetOpen = false
                onOpenWriter(occasion.key, null)
            },
            onDismiss = { sheetOpen = false },
        )
    }
}

/** The letters screen without its view model. */
@Composable
fun LettersContent(
    state: LettersUiState,
    actions: LettersActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val shown = if (state.tab == LettersTab.ForYou) state.forYou else state.fromYou
    Column(modifier.fillMaxSize().background(colors.bg)) {
        FloveTopBar(title = stringResource(R.string.letters_title), onBack = actions.onBack)
        SegmentedControl(
            options =
                listOf(
                    stringResource(R.string.letters_tab_for_you, state.forYou.size),
                    stringResource(R.string.letters_tab_from_you, state.fromYou.size),
                ),
            selectedIndex = if (state.tab == LettersTab.ForYou) 0 else 1,
            onSelect = { index -> actions.onTab(if (index == 0) LettersTab.ForYou else LettersTab.FromYou) },
            modifier = Modifier.padding(horizontal = spacing.screen, vertical = spacing.s2),
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = spacing.screen, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            if (state.loaded && shown.isEmpty()) {
                item(key = "empty") { LettersEmpty(state.tab) }
            }
            items(shown, key = { it.id }) { letter ->
                LetterRow(
                    letter = letter,
                    senderIsMe = letter.fromUser == state.myId,
                    viewer = state.myId.orEmpty(),
                    partnerName = state.partnerName,
                    now = state.now,
                    onClick = { actions.onOpenLetter(letter) },
                    onDelete = { actions.onDeleteDraft(letter) },
                )
            }
            if (state.tab == LettersTab.ForYou && state.loaded) {
                item(key = "trust") { TrustLine() }
            }
        }
        FloveButton(
            text = stringResource(R.string.letters_write),
            onClick = actions.onWrite,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.screen)
                    .padding(bottom = spacing.s5),
            size = FloveButtonSize.Large,
            leadingIcon = FloveIcons.PenLine,
        )
    }
}

@Composable
private fun LettersEmpty(tab: LettersTab) {
    val forYou = tab == LettersTab.ForYou
    EmptyState(
        title =
            stringResource(
                if (forYou) R.string.letters_empty_for_you_title else R.string.letters_empty_from_you_title,
            ),
        body =
            stringResource(
                if (forYou) R.string.letters_empty_for_you_body else R.string.letters_empty_from_you_body,
            ),
        modifier = Modifier.padding(top = FloveTheme.spacing.s6),
        image = { SceneArt(Scene.Envelope, size = FloveTheme.sizes.sceneEmpty) },
    )
}

@Composable
private fun TrustLine() {
    val spacing = FloveTheme.spacing
    FloveCard(variant = FloveCardVariant.Flat, modifier = Modifier.fillMaxWidth().padding(top = spacing.s2)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
            Icon(FloveIcons.ShieldCheck, contentDescription = null, tint = FloveTheme.colors.mint)
            Text(
                stringResource(R.string.letters_trust),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
            )
        }
    }
}

/** One letter in a list: ready (glowing, floating), waiting (its countdown or condition), a draft, or opened. */
@Composable
private fun LetterRow(
    letter: Letter,
    senderIsMe: Boolean,
    viewer: String,
    partnerName: String,
    now: Instant,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val cardState = letter.cardState(viewer, now)
    val ready = cardState == LetterCardState.Ready
    FloveCard(
        modifier = Modifier.fillMaxWidth(),
        accent = letterLight(cardState),
        edge = ready,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
            EnvelopeScene(cardState)
            Column(Modifier.weight(1f)) {
                LetterEyebrow(cardState)
                Text(
                    letter.title,
                    style = FloveTheme.type.cardTitle,
                    color = colors.text,
                    modifier = Modifier.padding(top = spacing.s1),
                )
                Text(
                    letterCaption(letter, senderIsMe, partnerName),
                    style = FloveTheme.type.caption,
                    color = colors.text2,
                    modifier = Modifier.padding(top = spacing.s1),
                )
                WaitingDetail(letter, senderIsMe, viewer, partnerName, now)
                SenderStatus(letter, senderIsMe)
                if (ready) {
                    FloveButton(
                        text = stringResource(R.string.letters_view_open),
                        onClick = onClick,
                        modifier = Modifier.padding(top = spacing.s2),
                        variant = FloveButtonVariant.Premium,
                        size = FloveButtonSize.Small,
                    )
                }
            }
            Trailing(cardState, onDelete = onDelete)
        }
    }
}

@Composable
private fun LetterEyebrow(state: LetterCardState) {
    val colors = FloveTheme.colors
    when (state) {
        LetterCardState.Ready -> {
            Text(
                stringResource(R.string.letters_ready_eyebrow),
                style = FloveTheme.type.eyebrow,
                color = colors.peach,
            )
        }

        LetterCardState.Draft -> {
            Text(
                stringResource(R.string.letters_draft_eyebrow),
                style = FloveTheme.type.eyebrow,
                color = colors.text3,
            )
        }

        LetterCardState.Waiting, LetterCardState.Delivered, LetterCardState.Opened -> {
            Unit
        }
    }
}

/** What the sender sees of their own letter once it left them: delivered and waiting to be opened, or opened (H4). */
@Composable
internal fun SenderStatus(
    letter: Letter,
    senderIsMe: Boolean,
) {
    if (!senderIsMe) return
    val text =
        when {
            letter.isReady -> {
                stringResource(R.string.letters_delivered_unopened)
            }

            letter.isOpened -> {
                stringResource(
                    R.string.letters_opened_on,
                    formatInstantDay(letter.openedAt ?: letter.createdAt),
                )
            }

            else -> {
                return
            }
        }
    Text(
        text,
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
        modifier = Modifier.padding(top = FloveTheme.spacing.s2),
    )
}

/** Countdown and condition of a waiting letter: a date shows its countdown, a mood names the sentence it waits on. */
@Composable
internal fun WaitingDetail(
    letter: Letter,
    senderIsMe: Boolean,
    viewer: String,
    partnerName: String,
    now: Instant,
) {
    if (!letter.isWaiting || letter.cardState(viewer, now) == LetterCardState.Ready) return
    val spacing = FloveTheme.spacing
    val openAt = letter.openAt
    if (openAt != null) {
        CountdownLine(LetterCountdowns.of(openAt, now), modifier = Modifier.padding(top = spacing.s2))
    } else {
        val condition = letter.occasion.conditionRes(senderIsMe)
        if (condition != null) {
            Text(
                stringResource(condition, partnerName),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text2,
                modifier = Modifier.padding(top = spacing.s2),
            )
        }
    }
}

@Composable
private fun CountdownLine(
    countdown: Countdown,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    Column(modifier) {
        val text =
            when (countdown) {
                is Countdown.Days -> {
                    pluralStringResource(R.plurals.letters_opens_in_days, countdown.days.toInt(), countdown.days)
                }

                is Countdown.Hours -> {
                    pluralStringResource(R.plurals.letters_opens_in_hours, countdown.hours.toInt(), countdown.hours)
                }

                is Countdown.Minutes -> {
                    pluralStringResource(
                        R.plurals.letters_opens_in_minutes,
                        countdown.minutes.toInt(),
                        countdown.minutes,
                    )
                }

                Countdown.Now -> {
                    stringResource(R.string.letters_opens_now)
                }
            }
        Text(text, style = FloveTheme.type.small, color = FloveTheme.colors.text)
        Row(Modifier.padding(top = spacing.s2), horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
            when (countdown) {
                is Countdown.Days -> {
                    CountdownChip(stringResource(R.string.letters_chip_days, countdown.days))
                    CountdownChip(stringResource(R.string.letters_chip_hours, countdown.hours))
                }

                is Countdown.Hours -> {
                    CountdownChip(stringResource(R.string.letters_chip_hours, countdown.hours))
                    CountdownChip(stringResource(R.string.letters_chip_minutes, countdown.minutes))
                }

                is Countdown.Minutes -> {
                    CountdownChip(stringResource(R.string.letters_chip_minutes, countdown.minutes))
                }

                Countdown.Now -> {
                    Unit
                }
            }
            CountdownChip(
                text = null,
                icon = FloveIcons.Lock,
                description = stringResource(R.string.letters_chip_sealed),
            )
        }
    }
}

/** A countdown part: "313 d", "8 h", or the lock alone (its [description] is read aloud) where the text would wrap. */
@Composable
private fun CountdownChip(
    text: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    description: String? = null,
) {
    val colors = FloveTheme.colors
    val spacing = FloveTheme.spacing
    Row(
        Modifier
            .clip(RoundedCornerShape(FloveTheme.radii.sm))
            .background(colors.card2)
            .padding(horizontal = spacing.s2, vertical = spacing.s1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.s1),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = description, tint = colors.text2, modifier = Modifier.size(spacing.s3))
        }
        if (text != null) Text(text, style = FloveTheme.type.caption, color = colors.text2)
    }
}

@Composable
private fun Trailing(
    state: LetterCardState,
    onDelete: () -> Unit,
) {
    when (state) {
        LetterCardState.Waiting -> {
            Icon(FloveIcons.Lock, contentDescription = null, tint = FloveTheme.colors.text3)
        }

        LetterCardState.Draft -> {
            FloveIconButton(
                icon = FloveIcons.Trash2,
                contentDescription = stringResource(R.string.letters_delete_draft),
                onClick = onDelete,
                tint = FloveTheme.colors.text3,
            )
        }

        LetterCardState.Ready, LetterCardState.Delivered, LetterCardState.Opened -> {
            Unit
        }
    }
}

/** Warm when it is ready, a touch of peach while it waits, plain once it is read or still a draft. */
@Composable
private fun letterLight(state: LetterCardState): Color? =
    when (state) {
        LetterCardState.Ready, LetterCardState.Waiting -> FloveTheme.colors.peach
        LetterCardState.Delivered -> FloveTheme.colors.rose
        LetterCardState.Draft, LetterCardState.Opened -> null
    }

/** The drawn envelope of a letter card: sealed, or open once it was read. Only a letter that is ready moves. */
@Composable
private fun EnvelopeScene(state: LetterCardState) =
    SceneArt(
        if (state == LetterCardState.Opened) Scene.EnvelopeOpen else Scene.Envelope,
        size = FloveTheme.sizes.sceneSmall,
        animate = state == LetterCardState.Ready,
    )

/** The write sheet: the "Open when…" presets, each one a letter kind. Picking one opens the Writer. */
@Composable
internal fun LetterOccasionSheet(
    onPick: (LetterOccasion) -> Unit,
    onDismiss: () -> Unit,
) {
    FloveBottomSheet(onDismiss = onDismiss, accent = FloveTheme.colors.peach) {
        OccasionSheetContent(onPick)
    }
}

/** The write sheet without the sheet: the title, the hint, and the presets, two to a row. */
@Composable
internal fun ColumnScope.OccasionSheetContent(onPick: (LetterOccasion) -> Unit) {
    val spacing = FloveTheme.spacing
    Text(stringResource(R.string.letters_sheet_title), style = FloveTheme.type.heading, color = FloveTheme.colors.text)
    Text(
        stringResource(R.string.letters_sheet_body),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text3,
        modifier = Modifier.padding(top = spacing.s1),
    )
    Column(Modifier.padding(top = spacing.s4), verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        LetterOccasion.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
                pair.forEach { occasion ->
                    OccasionButton(occasion, onClick = { onPick(occasion) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun OccasionButton(
    occasion: LetterOccasion,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Row(
        modifier
            .height(FloveTheme.sizes.letterOccasion)
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.line2, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        if (occasion.needsDate) {
            Icon(FloveIcons.Calendar, contentDescription = null, tint = colors.peach)
        }
        Text(
            stringResource(occasion.labelRes()),
            style = FloveTheme.type.chip,
            color = colors.text,
            textAlign = TextAlign.Start,
        )
    }
}
