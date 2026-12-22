package com.hypergrapher.flove.feature.us

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.model.nav.JarKey
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.feature.rituals.AppreciationSheet
import kotlinx.coroutines.launch

/** The Jar: every note of the couple as a grid, newest first, with a heart on the notes I received (M10). */
@Composable
fun JarRoute(
    onBack: () -> Unit,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    val toast = rememberFloveToastState()
    val scope = rememberCoroutineScope()
    val heartFailed = stringResource(R.string.jar_heart_failed)
    LaunchedEffect(viewModel) {
        viewModel.heartFeedback.collect { toast.show(heartFailed) }
    }
    var adding by rememberSaveable { mutableStateOf(false) }
    val sentText = stringResource(R.string.us_appreciate_sent, state.partnerName)
    Box(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        JarContent(
            state = state,
            onBack = onBack,
            onAdd = { adding = true },
            onHeart = viewModel::heart,
        )
        if (adding) {
            AppreciationSheet(
                onDismiss = { adding = false },
                onSent = {
                    adding = false
                    scope.launch { toast.show(sentText) }
                },
                onOpenPremium = onOpenPremium,
            )
        }
        FloveToastHost(toast, accent = FloveTheme.colors.rose)
    }
}

/** The Jar without its view model: the top bar, the add action, the empty state or the grid of notes. */
@Composable
fun JarContent(
    state: JarUiState,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onAdd: () -> Unit = {},
    onHeart: (Appreciation) -> Unit = {},
) {
    val spacing = FloveTheme.spacing
    val notes = state.notes
    Column(modifier.fillMaxSize().statusBarsPadding()) {
        FloveTopBar(
            title = stringResource(R.string.us_jar_title),
            subtitle = pluralStringResource(R.plurals.us_tile_jar_notes, state.notesInJar, state.notesInJar),
            onBack = onBack,
            modifier = Modifier.padding(horizontal = spacing.s2),
        )
        when {
            notes == null -> {
                Box(Modifier.fillMaxSize())
            }

            notes.isEmpty() -> {
                EmptyState(
                    title = stringResource(R.string.jar_empty_title),
                    body = stringResource(R.string.jar_empty_body, state.partnerName),
                    modifier = Modifier.padding(horizontal = spacing.screen),
                    image = {
                        SceneArt(Scene.Jar, size = FloveTheme.sizes.sceneEmpty, fill = 0f)
                    },
                    action = {
                        FloveButton(
                            text = stringResource(R.string.jar_add_note),
                            onClick = onAdd,
                            leadingIcon = FloveIcons.Plus,
                        )
                    },
                )
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(GRID_COLUMNS),
                    contentPadding =
                        PaddingValues(
                            start = spacing.screen,
                            end = spacing.screen,
                            top = spacing.s3,
                            // review M10 M4: the Jar is a pushed screen, there is no tab bar to clear
                            bottom =
                                WindowInsets.navigationBars
                                    .asPaddingValues()
                                    .calculateBottomPadding() + spacing.s6,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(spacing.s3),
                    verticalArrangement = Arrangement.spacedBy(spacing.s3),
                ) {
                    item(span = { GridItemSpan(GRID_COLUMNS) }) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(spacing.s3),
                        ) {
                            SceneArt(
                                Scene.Jar,
                                size = FloveTheme.sizes.sceneEmpty,
                                fill = jarFill(state.notesInJar),
                            )
                            FloveButton(
                                text = stringResource(R.string.jar_add_note),
                                onClick = onAdd,
                                modifier = Modifier.fillMaxWidth(),
                                leadingIcon = FloveIcons.Plus,
                            )
                        }
                    }
                    items(notes, key = { it.id }) { note ->
                        JarNote(
                            note = note,
                            fromMe = note.fromUser == state.myId,
                            partnerName = state.partnerName,
                            onHeart = { onHeart(note) },
                        )
                    }
                }
            }
        }
    }
}

/** One folded note: the text, who it is from or to, and a heart for the notes I received. */
@Composable
private fun JarNote(
    note: Appreciation,
    fromMe: Boolean,
    partnerName: String,
    onHeart: () -> Unit,
) {
    val colors = FloveTheme.colors
    // The light is the writer's colour, as on the avatars: violet for me, rose for my partner.
    FloveCard(Modifier.fillMaxWidth(), accent = if (fromMe) colors.violet2 else colors.rose) {
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
            Text(
                note.body,
                style = FloveTheme.type.body,
                color = colors.text,
                maxLines = NOTE_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (fromMe) {
                    stringResource(R.string.jar_to_partner, partnerName)
                } else {
                    stringResource(R.string.jar_from_partner, partnerName)
                },
                style = FloveTheme.type.caption,
                color = if (fromMe) colors.violet2 else colors.roseText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!fromMe) {
                JarHeart(hearted = note.heartedAt != null, onClick = onHeart)
            }
        }
    }
}

/** The heart under a note I received: one component with two states, a 48 dp target either way (review M10 L7). */
@Composable
private fun JarHeart(
    hearted: Boolean,
    onClick: () -> Unit,
) {
    val colors = FloveTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        FloveIconButton(
            icon = if (hearted) FloveIcons.HeartFilled else FloveIcons.Heart,
            contentDescription = stringResource(if (hearted) R.string.jar_hearted else R.string.jar_heart_cd),
            onClick = onClick,
            enabled = !hearted,
            filled = hearted,
            tint = colors.rose,
        )
        Text(
            stringResource(if (hearted) R.string.jar_hearted else R.string.jar_heart_label),
            style = FloveTheme.type.caption,
            color = if (hearted) colors.roseText else colors.text3,
            modifier = Modifier.padding(start = FloveTheme.spacing.s1),
        )
    }
}

/** Registers the Jar's destination, pushed on top of the Us tab. */
fun EntryProviderScope<NavKey>.jarEntry(
    onBack: () -> Unit,
    onOpenPremium: () -> Unit,
) {
    entry<JarKey> {
        JarRoute(onBack = onBack, onOpenPremium = onOpenPremium)
    }
}

private const val GRID_COLUMNS = 2
private const val NOTE_MAX_LINES = 6
