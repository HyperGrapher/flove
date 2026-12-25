package com.hypergrapher.flove.feature.memories

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveDatePickerDialog
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.FloveToastState
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.PhotoImage
import com.hypergrapher.flove.core.designsystem.PhotoRemoveButton
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.dashedBorder
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.model.memories.FREE_PHOTO_LIMIT
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.PREMIUM_PHOTO_LIMIT
import com.hypergrapher.flove.core.premium.PremiumFeature
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.PickSong
import com.hypergrapher.flove.core.ui.songs.SongChoiceRow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** The map slides over the form, which keeps what was typed. */
@Composable
private fun SpotPickerLayer(
    viewModel: MemoryEditorViewModel,
    open: Boolean,
    onDone: () -> Unit,
) {
    AnimatedVisibility(
        open,
        enter = fadeIn() + slideInVertically { it / SLIDE_PART },
        exit = fadeOut() + slideOutVertically { it / SLIDE_PART },
    ) {
        SpotPickerRoute(
            viewModel,
            onPicked = {
                viewModel.setPosition(it)
                onDone()
            },
            onBack = onDone,
        )
    }
}

private const val SLIDE_PART = 8

/** One tile of the photo grid in the editor. */
private sealed interface EditorTile {
    data class Saved(
        val photo: MemoryPhoto,
    ) : EditorTile

    data class Picked(
        val uri: Uri,
    ) : EditorTile

    data object Add : EditorTile
}

/** What the editor does when the person acts; the route wires each one to the view model. */
class MemoryEditorActions(
    val onBack: () -> Unit = {},
    val onTitle: (String) -> Unit = {},
    val onPlace: (String) -> Unit = {},
    val onSide: (String) -> Unit = {},
    val onDate: () -> Unit = {},
    val onAddPhotos: () -> Unit = {},
    val onRemoveSaved: (MemoryPhoto) -> Unit = {},
    val onRemovePicked: (Uri) -> Unit = {},
    val onOpenPremium: (PremiumFeature) -> Unit = {},
    val onSave: () -> Unit = {},
    val onPickSpot: () -> Unit = {},
    val onRemoveSpot: () -> Unit = {},
    val onPickSong: () -> Unit = {},
    val onRemoveSong: () -> Unit = {},
)

/** The memory editor (M11): create a memory, or edit the one [memoryId] names; [prefillTitle] comes from a question. */
@Composable
fun MemoryEditorRoute(
    memoryId: String?,
    prefillTitle: String?,
    onBack: () -> Unit,
    onOpenPremium: (PremiumFeature) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MemoryEditorViewModel = hiltViewModel(),
) {
    LaunchedEffect(memoryId, prefillTitle) { viewModel.open(memoryId, prefillTitle) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val toast = rememberFloveToastState()
    val removeFailed = stringResource(R.string.memory_remove_failed)
    var picking by rememberSaveable { mutableStateOf(false) }
    var pickingSong by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    // How many of the last picked photos did not fit; shown once as a toast (review M11 L3).
    var notFitting by rememberSaveable { mutableIntStateOf(0) }
    val notFittingText = pluralStringResource(R.plurals.memory_picked_over_limit, notFitting, notFitting, state.limit)
    LaunchedEffect(notFitting) {
        if (notFitting > 0) {
            toast.show(notFittingText)
            notFitting = 0
        }
    }
    val onPicked: (List<Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) notFitting = viewModel.addPicked(uris)
    }
    val picker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.PickMultipleVisualMedia(maxItems = state.remaining.coerceAtLeast(2)),
            onPicked,
        )
    // With one place left the multi picker (at least two) would hand over a photo that cannot be kept (L3).
    val singlePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) onPicked(listOf(uri))
        }
    SaveResultEffect(viewModel, toast, onBack)
    BackHandler(enabled = state.saving) {}
    val actions =
        MemoryEditorActions(
            onBack = { if (!state.saving) onBack() },
            onTitle = viewModel::setTitle,
            onPlace = viewModel::setPlace,
            onSide = viewModel::setSide,
            onDate = { showDatePicker = true },
            onAddPhotos = {
                val imagesOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                if (state.remaining == 1) singlePicker.launch(imagesOnly) else picker.launch(imagesOnly)
            },
            onRemoveSaved = { photo ->
                scope.launch {
                    if (viewModel.removeExisting(photo.id) is Outcome.Failure) toast.show(removeFailed)
                }
            },
            onRemovePicked = viewModel::removePicked,
            onOpenPremium = onOpenPremium,
            onSave = viewModel::save,
            onPickSpot = { picking = true },
            onRemoveSpot = { viewModel.setPosition(null) },
            onPickSong = { pickingSong = true },
            onRemoveSong = { viewModel.setSong(null) },
        )

    Box(modifier.fillMaxSize()) {
        MemoryEditorContent(state = state, actions = actions, modifier = Modifier.fillMaxSize())
        FloveToastHost(toast, accent = FloveTheme.colors.violet2)
        SpotPickerLayer(viewModel, picking, onDone = { picking = false })
    }
    PickSong(pickingSong, viewModel::setSong, onClose = { pickingSong = false })
    if (showDatePicker) {
        FloveDatePickerDialog(
            initial = state.date,
            maxDate = state.today,
            onPicked = {
                viewModel.setDate(it)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

/** Closes the editor when a save worked; otherwise tells the person what went wrong. */
@Composable
private fun SaveResultEffect(
    viewModel: MemoryEditorViewModel,
    toast: FloveToastState,
    onBack: () -> Unit,
) {
    val saveFailed = stringResource(R.string.memory_save_failed)
    val dateInvalid = stringResource(R.string.memory_date_invalid)
    LaunchedEffect(viewModel) {
        viewModel.saveResults.collect { result ->
            when (result) {
                is Outcome.Success -> {
                    onBack()
                }

                // A missing title shows on its field; anything else is the server or the network.
                is Outcome.Failure -> {
                    val error = result.error
                    when {
                        error is FloveError.Validation && error.field == "title" -> Unit
                        error is FloveError.Validation && error.field == "happened_on" -> toast.show(dateInvalid)
                        else -> toast.show(saveFailed)
                    }
                }
            }
        }
    }
}

/** The editor's screen without its view model: the top bar, the fields, the photo grid and the save button. */
@Composable
fun MemoryEditorContent(
    state: MemoryEditorState,
    actions: MemoryEditorActions,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    Box(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            FloveTopBar(
                title = stringResource(if (state.memoryId == null) R.string.memory_new else R.string.memory_edit),
                scrolled = scroll.isScrolledPastTopBarThreshold(),
                onBack = actions.onBack,
            )
            if (!state.loaded) {
                Box(Modifier.weight(1f).fillMaxWidth())
            } else {
                EditorFields(
                    state = state,
                    scroll = scroll,
                    onTitle = actions.onTitle,
                    onPlace = actions.onPlace,
                    onSide = actions.onSide,
                    onDate = actions.onDate,
                    song = {
                        val book = LocalSongBook.current
                        SongChoiceRow(state.song.shown(book::song), actions.onPickSong, actions.onRemoveSong)
                    },
                    spot = {
                        SpotRow(
                            set = state.position != null,
                            premium = state.premium,
                            onPick = {
                                if (state.premium) {
                                    actions.onPickSpot()
                                } else {
                                    actions.onOpenPremium(PremiumFeature.MemoryPlaces)
                                }
                            },
                            onRemove = actions.onRemoveSpot,
                        )
                    },
                    modifier = Modifier.weight(1f),
                    tiles = {
                        PhotoGrid(
                            state = state,
                            onAdd = actions.onAddPhotos,
                            onRemoveSaved = actions.onRemoveSaved,
                            onRemovePicked = actions.onRemovePicked,
                            onOpenPremium = { actions.onOpenPremium(PremiumFeature.Photos) },
                        )
                    },
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = FloveTheme.spacing.screen,
                        vertical = FloveTheme.spacing.s4,
                    ).navigationBarsPadding()
                    .imePadding(),
            ) {
                FloveButton(
                    text = stringResource(R.string.memory_save),
                    onClick = actions.onSave,
                    modifier = Modifier.fillMaxWidth(),
                    size = FloveButtonSize.Large,
                    enabled = state.loaded && !state.saving,
                    loading = state.saving,
                )
            }
        }
    }
}

@Composable
private fun EditorFields(
    state: MemoryEditorState,
    scroll: ScrollState,
    onTitle: (String) -> Unit,
    onPlace: (String) -> Unit,
    onSide: (String) -> Unit,
    onDate: () -> Unit,
    song: @Composable () -> Unit,
    spot: @Composable () -> Unit,
    tiles: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = spacing.screen)) {
        FloveTextField(
            value = state.title,
            onValueChange = onTitle,
            label = stringResource(R.string.memory_field_title),
            placeholder = stringResource(R.string.memory_field_title_hint),
            error = if (state.titleMissing) stringResource(R.string.memory_title_required) else null,
            modifier = Modifier.fillMaxWidth().padding(top = spacing.s2),
        )
        ListGroup(Modifier.fillMaxWidth().padding(top = spacing.s4)) {
            ListRow(
                title = MemoryFormat.full(state.date, locale),
                subtitle = stringResource(R.string.memory_field_date),
                icon = FloveIcons.Calendar,
                onClick = onDate,
            )
            song()
        }
        FloveTextField(
            value = state.place,
            onValueChange = onPlace,
            label = stringResource(R.string.memory_field_place),
            placeholder = stringResource(R.string.memory_field_place_hint),
            modifier = Modifier.fillMaxWidth().padding(top = spacing.s4),
        )
        spot()
        SectionHeader(
            title = stringResource(R.string.memory_photos),
            actionText =
                stringResource(
                    R.string.memory_photos_count,
                    state.existing.size + state.picked.size,
                    state.limit,
                ),
            modifier = Modifier.padding(top = spacing.s6),
        )
        tiles()
        FloveTextArea(
            value = state.side,
            onValueChange = onSide,
            label = stringResource(R.string.memory_side_mine),
            placeholder = stringResource(R.string.memory_side_hint),
            maxLength = SIDE_MAX,
            modifier = Modifier.fillMaxWidth().padding(top = spacing.s6, bottom = spacing.s4),
        )
    }
}

/** The photos of the memory in rows of three: the saved ones, the picked ones, and a tile to add more. */
@Composable
private fun PhotoGrid(
    state: MemoryEditorState,
    onAdd: () -> Unit,
    onRemoveSaved: (MemoryPhoto) -> Unit,
    onRemovePicked: (Uri) -> Unit,
    onOpenPremium: () -> Unit,
) {
    val gap = FloveTheme.spacing.s1
    val tiles =
        buildList {
            state.existing.forEach { add(EditorTile.Saved(it)) }
            state.picked.forEach { add(EditorTile.Picked(it)) }
            if (state.remaining > 0) add(EditorTile.Add)
        }
    Column(
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s3),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        tiles.chunked(COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { tile ->
                    Box(Modifier.weight(1f).aspectRatio(1f)) {
                        EditorPhotoTile(tile, state, onAdd, onRemoveSaved, onRemovePicked)
                    }
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (state.remaining == 0) PhotoLimitNote(state, onOpenPremium)
    }
}

/** One tile of the photo grid: a saved or picked photo with its remove button, or the dashed add tile. */
@Composable
private fun BoxScope.EditorPhotoTile(
    tile: EditorTile,
    state: MemoryEditorState,
    onAdd: () -> Unit,
    onRemoveSaved: (MemoryPhoto) -> Unit,
    onRemovePicked: (Uri) -> Unit,
) {
    val c = FloveTheme.colors
    when (tile) {
        is EditorTile.Saved -> {
            PhotoImage(
                model = state.urls[tile.photo.smallPath],
                cacheKey = photoCacheKey(tile.photo.smallPath, full = false),
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(FloveTheme.radii.md),
            )
            PhotoRemoveButton(
                contentDescription = stringResource(R.string.memory_photo_remove),
                onClick = { onRemoveSaved(tile.photo) },
                modifier = Modifier.align(Alignment.TopEnd).padding(FloveTheme.spacing.s1),
            )
        }

        is EditorTile.Picked -> {
            PhotoImage(
                model = tile.uri,
                cacheKey = tile.uri.toString(),
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(FloveTheme.radii.md),
            )
            PhotoRemoveButton(
                contentDescription = stringResource(R.string.memory_photo_remove),
                onClick = { onRemovePicked(tile.uri) },
                modifier = Modifier.align(Alignment.TopEnd).padding(FloveTheme.spacing.s1),
            )
        }

        EditorTile.Add -> {
            val shape = RoundedCornerShape(FloveTheme.radii.md)
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(c.card)
                    .dashedBorder(shape, c.line2)
                    .clickable(role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    FloveIcons.Plus,
                    contentDescription = stringResource(R.string.memory_photos_add),
                    tint = c.text2,
                    modifier = Modifier.size(FloveTheme.spacing.s6),
                )
            }
        }
    }
}

/** Shown when the photo limit is reached: the limit, and for free couples the way to premium. */
@Composable
private fun PhotoLimitNote(
    state: MemoryEditorState,
    onOpenPremium: () -> Unit,
) {
    Text(
        if (state.premium) {
            stringResource(R.string.memory_photos_full, state.limit)
        } else {
            stringResource(R.string.memory_photos_full_free, FREE_PHOTO_LIMIT, PREMIUM_PHOTO_LIMIT)
        },
        style = FloveTheme.type.caption,
        color = FloveTheme.colors.text3,
        modifier = Modifier.padding(top = FloveTheme.spacing.s2),
    )
    if (!state.premium) {
        FloveButton(
            text = stringResource(R.string.memory_go_premium),
            onClick = onOpenPremium,
            variant = FloveButtonVariant.Premium,
            modifier = Modifier.padding(top = FloveTheme.spacing.s2),
        )
    }
}

private const val COLUMNS = 3
