package com.hypergrapher.flove.feature.rituals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.HeartRating
import com.hypergrapher.flove.core.designsystem.HeartRow
import com.hypergrapher.flove.core.designsystem.ImagePlaceholder
import com.hypergrapher.flove.core.designsystem.Mood
import com.hypergrapher.flove.core.designsystem.MoodGrid
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.model.nav.TonightKey
import com.hypergrapher.flove.core.model.rituals.RitualLimits

/** The Tonight screen (docs/design/04-screens.md, 07-tonight.html): night palette, three steps, one Violet button. */
@Composable
fun TonightScreen(
    modifier: Modifier = Modifier,
    viewModel: TonightViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = rememberFloveToastState()
    val savedText = stringResource(R.string.tonight_saved)
    LaunchedEffect(viewModel) { viewModel.saved.collect { toast.show(savedText) } }
    Box(modifier.fillMaxSize()) {
        TonightContent(
            state = state,
            onBack = onBack,
            onSelectMood = viewModel::selectMood,
            onSelectRating = viewModel::selectRating,
            onLine = viewModel::setLine,
            onStarter = viewModel::addStarter,
            onSave = viewModel::save,
        )
        FloveToastHost(toast)
    }
}

/** Test tag of the Save button: the layout check keeps it clear of the tab bar (review M09 H3). */
const val TONIGHT_SAVE_TAG = "tonight_save"

@Composable
fun TonightContent(
    state: TonightUi,
    onBack: () -> Unit,
    onSelectMood: (Mood) -> Unit,
    onSelectRating: (Int) -> Unit,
    onLine: (String) -> Unit,
    onStarter: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    Box(modifier.fillMaxSize().background(FloveBrushes.night)) {
        Box(Modifier.fillMaxSize().background(FloveBrushes.tonightGlow))
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            FloveTopBar(title = stringResource(R.string.tonight_title), onBack = onBack)
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.screen),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.s4),
            ) {
                TonightIntro()
                MoodStep(state, onSelectMood)
                RatingStep(state, onSelectRating)
                LineStep(state, onLine, onStarter)
                Spacer(Modifier.height(spacing.s2))
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(horizontal = spacing.screen)
                    .padding(bottom = spacing.s4),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                if (state.error != null) {
                    Text(
                        if (state.error == FloveError.Conflict) {
                            stringResource(R.string.tonight_conflict, state.partnerName)
                        } else {
                            stringResource(R.string.tonight_error)
                        },
                        style = FloveTheme.type.small,
                        color = c.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.locked) {
                    Text(
                        stringResource(R.string.tonight_locked_note),
                        style = FloveTheme.type.small,
                        color = c.text2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!state.locked) {
                    FloveButton(
                        text = stringResource(R.string.tonight_save),
                        onClick = onSave,
                        variant = FloveButtonVariant.Violet,
                        enabled = state.canSave,
                        loading = state.saving,
                        modifier = Modifier.fillMaxWidth().testTag(TONIGHT_SAVE_TAG),
                    )
                }
            }
        }
    }
}

@Composable
private fun MoodStep(
    state: TonightUi,
    onSelect: (Mood) -> Unit,
) {
    StepCard(number = 1, title = stringResource(R.string.tonight_step_mood), done = state.mood != null) {
        Text(
            stringResource(R.string.tonight_step_mood_shared, state.partnerName),
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text3,
        )
        MoodGrid(
            selected = state.mood,
            onSelect = { if (!state.locked) onSelect(it) },
            modifier = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2),
        )
    }
}

@Composable
private fun RatingStep(
    state: TonightUi,
    onSelect: (Int) -> Unit,
) {
    val spacing = FloveTheme.spacing
    StepCard(number = 2, title = stringResource(R.string.tonight_step_rate), done = state.rating != null) {
        if (state.locked) {
            HeartRow(rating = state.rating ?: 0, modifier = Modifier.fillMaxWidth())
        } else {
            HeartRating(rating = state.rating ?: 0, onRatingChange = onSelect, modifier = Modifier.fillMaxWidth())
        }
        PartnerRatingPanel(state = state, modifier = Modifier.padding(top = spacing.s3))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineStep(
    state: TonightUi,
    onLine: (String) -> Unit,
    onStarter: (String) -> Unit,
) {
    val spacing = FloveTheme.spacing
    StepCard(
        number = 3,
        title = stringResource(R.string.tonight_step_line),
        trailing = stringResource(R.string.tonight_optional),
        done = false,
    ) {
        FloveTextArea(
            value = state.line,
            onValueChange = onLine,
            label = stringResource(R.string.tonight_step_line),
            placeholder = stringResource(R.string.tonight_line_hint),
            maxLength = RitualLimits.LINE_MAX,
            modifier = Modifier.fillMaxWidth(),
        )
        // wraps onto a second row when a language needs the room (small_de), instead of squeezing the labels
        FlowRow(
            Modifier.fillMaxWidth().padding(top = spacing.s2),
            horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            StarterChip(R.string.tonight_starter_best, onStarter)
            StarterChip(R.string.tonight_starter_needed, onStarter)
            StarterChip(R.string.tonight_starter_tomorrow, onStarter)
        }
    }
}

@Composable
private fun StarterChip(
    text: Int,
    onStarter: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(text)
    FloveButton(
        text = label,
        onClick = { onStarter(label) },
        variant = FloveButtonVariant.Soft,
        size = FloveButtonSize.Small,
        modifier = modifier,
    )
}

/** A numbered step card: the number turns mint once the step is done. */
@Composable
private fun StepCard(
    number: Int,
    title: String,
    done: Boolean,
    trailing: String? = null,
    content: @Composable () -> Unit,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    FloveCard(modifier = Modifier.fillMaxWidth(), variant = FloveCardVariant.Large) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                StepNumber(number, done)
                Text(title, style = FloveTheme.type.section, color = c.text, modifier = Modifier.weight(1f))
                trailing?.let { Text(it, style = FloveTheme.type.caption, color = c.text3) }
            }
            content()
        }
    }
}

@Composable
private fun StepNumber(
    number: Int,
    done: Boolean,
) {
    val c = FloveTheme.colors
    Box(
        Modifier
            .size(FloveTheme.sizes.stepMark)
            .clip(CircleShape)
            .background(if (done) c.mint else c.violetSoft),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number.toString(),
            style = FloveTheme.type.label,
            color = if (done) c.bg else c.violetText,
        )
    }
}

/** The top of Tonight: the eyebrow, the moon art and the headline with who it is shared with. */
@Composable
private fun TonightIntro() {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    Text(
        stringResource(R.string.tonight_eyebrow),
        style = FloveTheme.type.eyebrow,
        color = c.indigo,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = spacing.s2),
    )
    ImagePlaceholder(
        modifier = Modifier.size(FloveTheme.sizes.art),
        label = stringResource(R.string.tonight_art_label),
        shape = CircleShape,
    )
    Text(
        stringResource(R.string.tonight_headline),
        style = FloveTheme.type.title,
        color = c.text,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(R.string.tonight_intro),
        style = FloveTheme.type.small,
        color = c.text2,
        textAlign = TextAlign.Center,
    )
}

/** Entry for the Tonight route; the app adds it to the tab's entries. */
fun EntryProviderScope<NavKey>.tonightEntry(onBack: () -> Unit) {
    entry<TonightKey> { TonightScreen(onBack = onBack) }
}
