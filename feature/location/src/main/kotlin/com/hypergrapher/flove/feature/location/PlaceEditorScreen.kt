package com.hypergrapher.flove.feature.location

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.GlassSurface
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.StepSlider
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.map.FloveMapState
import com.hypergrapher.flove.core.map.MapPicker
import com.hypergrapher.flove.core.map.MapScale
import com.hypergrapher.flove.core.model.location.DistanceText
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.PlaceIcon

/** What the editor of a place does. */
class PlaceEditorActions(
    val onBack: () -> Unit = {},
    val onName: (String) -> Unit = {},
    val onIcon: (PlaceIcon) -> Unit = {},
    val onRadius: (Int) -> Unit = {},
    val onHere: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

private enum class PlaceSheet { None, Discard, Delete }

@Composable
fun PlaceEditorRoute(
    placeId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaceEditorViewModel =
        hiltViewModel<PlaceEditorViewModel, PlaceEditorViewModel.Factory>(
            key = "place-$placeId",
        ) { it.create(placeId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = rememberFloveToastState()
    val resources = LocalResources.current
    val map = remember { FloveMapState() }
    var sheet by rememberSaveable { mutableStateOf(PlaceSheet.None) }
    val names = PlaceIcon.entries.associateWith { stringResource(it.label()) }
    LaunchedEffect(viewModel) { viewModel.note.collect { toast.show(resources.getString(it.text)) } }
    LaunchedEffect(map.byFinger, map.centre) { if (map.byFinger) viewModel.onDragged(map.centre) }
    LaunchedEffect(map.moving, state.point) {
        val point = state.point
        if (!map.moving && point != null) viewModel.onRest(point)
    }
    val back = { if (state.dirty) sheet = PlaceSheet.Discard else onBack() }
    BackHandler(state.dirty && sheet == PlaceSheet.None, back)
    Box(modifier.fillMaxSize()) {
        PlaceEditorContent(
            state,
            map,
            PlaceEditorActions(
                onBack = back,
                onName = viewModel::setName,
                onIcon = { viewModel.setIcon(it, names) },
                onRadius = viewModel::setRadius,
                onHere = viewModel::useWhereIAm,
                onSave = { viewModel.save(onBack) },
                onDelete = { sheet = PlaceSheet.Delete },
            ),
            onJumped = viewModel::jumped,
        )
        FloveToastHost(toast, accent = FloveTheme.colors.sky)
    }
    when (sheet) {
        PlaceSheet.None -> {
            Unit
        }

        PlaceSheet.Discard -> {
            FloveBottomSheet({ sheet = PlaceSheet.None }) {
                Decide(R.string.place_discard_title, R.string.place_discard, onBack) { sheet = PlaceSheet.None }
            }
        }

        PlaceSheet.Delete -> {
            FloveBottomSheet({ sheet = PlaceSheet.None }) {
                Decide(R.string.place_delete_title, R.string.place_delete, {
                    sheet = PlaceSheet.None
                    viewModel.delete(onBack)
                }) { sheet = PlaceSheet.None }
            }
        }
    }
}

@Composable
private fun ColumnScope.Decide(
    title: Int,
    yes: Int,
    onYes: () -> Unit,
    onNo: () -> Unit,
) {
    Text(stringResource(title), style = FloveTheme.type.heading, color = FloveTheme.colors.text)
    FloveButton(
        stringResource(yes),
        onYes,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s5),
        FloveButtonVariant.Danger,
    )
    FloveButton(
        stringResource(R.string.place_keep),
        onNo,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2),
        FloveButtonVariant.Ghost,
    )
}

/** A place without its view model: the map with the pin above, the form below; the button stays in reach. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceEditorContent(
    state: PlaceEditorUiState,
    map: FloveMapState,
    actions: PlaceEditorActions,
    modifier: Modifier = Modifier,
    onJumped: () -> Unit = {},
) {
    val spacing = FloveTheme.spacing
    val typing = WindowInsets.isImeVisible
    BoxWithConstraints(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        // the map makes room for the keyboard
        val mapHeight by animateDpAsState(
            maxHeight * if (typing) MAP_TYPING else MAP_PART,
            if (rememberAnimationsEnabled()) spring() else snap(),
            label = "map",
        )
        val circleRoom = minOf(maxWidth, maxHeight * MAP_PART)
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            FloveTopBar(
                stringResource(if (state.editing) R.string.place_edit_title else R.string.place_new_title),
                onBack = actions.onBack,
            )
            PlaceMap(state, map, actions, onJumped, mapHeight, circleRoom)
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.screen, vertical = spacing.s4),
                verticalArrangement = Arrangement.spacedBy(spacing.s4),
            ) { PlaceForm(state, actions) }
            if (state.loaded && state.point == null) {
                Text(
                    stringResource(R.string.place_point_missing),
                    Modifier.fillMaxWidth().padding(horizontal = spacing.screen).padding(top = spacing.s3),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                    textAlign = TextAlign.Center,
                )
            }
            FloveButton(
                stringResource(R.string.place_save),
                actions.onSave,
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.screen, vertical = spacing.s3),
                size = FloveButtonSize.Large,
                loading = state.busy,
                enabled = state.loaded && state.point != null && !state.busy,
            )
        }
    }
}

@Composable
private fun PlaceMap(
    state: PlaceEditorUiState,
    map: FloveMapState,
    actions: PlaceEditorActions,
    onJumped: () -> Unit,
    height: Dp,
    /** What the circle is fitted into; it stays the same while the keyboard is open. */
    side: Dp,
) {
    fun zoomed(at: GeoPoint) = MapScale.zoomFor(state.radiusM * CIRCLE_ROOM, side.value.toDouble(), at.lat)
    // a new map (the screen was turned) starts at the spot I already chose
    LaunchedEffect(Unit) { if (state.jumpTo == null) state.point?.let { map.moveTo(it, zoomed(it), animate = false) } }
    LaunchedEffect(state.jumpTo) {
        state.jumpTo?.let {
            map.moveTo(it, zoomed(it), animate = map.zoom > FloveMapState.FAR + 1)
            onJumped()
        }
    }
    // a bigger circle asks for a wider look
    var drawn by remember { mutableStateOf(state.radiusM) }
    LaunchedEffect(state.radiusM) {
        if (drawn != state.radiusM && map.zoom > FloveMapState.FAR + 1) {
            val at = state.point ?: map.centre
            map.moveTo(at, zoomed(at))
        }
        drawn = state.radiusM
    }
    Box(Modifier.fillMaxWidth().height(height)) {
        MapPicker(map, state.icon.image(), Modifier.fillMaxSize(), state.radiusM)
        GlassSurface(
            Modifier
                .align(Alignment.TopEnd)
                .padding(FloveTheme.spacing.s3)
                .border(1.dp, FloveTheme.colors.line2, CircleShape),
            CircleShape,
        ) {
            FloveButton(
                stringResource(R.string.place_here),
                actions.onHere,
                variant = FloveButtonVariant.Ghost,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.LocateFixed,
                loading = state.locating,
            )
        }
    }
}

@Composable
private fun PlaceForm(
    state: PlaceEditorUiState,
    actions: PlaceEditorActions,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        PlaceIcon.entries.forEach { icon ->
            FloveChip(stringResource(icon.label()), state.icon == icon, { actions.onIcon(icon) }, icon = icon.image())
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        FloveTextField(
            state.name,
            actions.onName,
            stringResource(R.string.place_name),
            placeholder = stringResource(R.string.place_name_hint),
            error = if (state.nameMissing) stringResource(R.string.place_name_missing) else null,
        )
        val suggestion = state.suggestion
        val animate = rememberAnimationsEnabled()
        AnimatedVisibility(
            suggestion != null && suggestion != state.name,
            enter = if (animate) fadeIn() + expandVertically() else EnterTransition.None,
            exit = if (animate) fadeOut() + shrinkVertically() else ExitTransition.None,
        ) {
            FloveChip(
                suggestion.orEmpty(),
                false,
                { actions.onName(suggestion.orEmpty()) },
                icon = FloveIcons.MapPin,
            )
        }
    }
    Column {
        val size = DistanceText.of(state.radiusM.toDouble(), locale)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.place_radius),
                Modifier.weight(1f),
                style = FloveTheme.type.label,
                color = c.text,
            )
            Text(size, style = FloveTheme.type.cardName, color = c.sky)
        }
        StepSlider(
            state.radiusM,
            actions.onRadius,
            Place.MIN_RADIUS_M..Place.MAX_RADIUS_M,
            Place.RADIUS_STEP_M,
            stringResource(R.string.place_radius),
            size,
        )
        Text(stringResource(R.string.place_radius_hint), style = FloveTheme.type.caption, color = c.text2)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.s3), verticalAlignment = Alignment.CenterVertically) {
        IconTile(FloveIcons.EyeOff, tint = c.mint, compact = true)
        Text(
            stringResource(R.string.place_private, state.partnerName),
            Modifier.weight(1f),
            style = FloveTheme.type.small,
            color = c.text2,
        )
    }
    if (state.editing) {
        FloveButton(
            stringResource(R.string.place_delete),
            actions.onDelete,
            Modifier.fillMaxWidth(),
            FloveButtonVariant.Ghost,
            enabled = !state.busy,
        )
    }
}

private const val MAP_PART = 0.36f
private const val MAP_TYPING = 0.16f

/** The circle's diameter and some room around it, in radii. */
private const val CIRCLE_ROOM = 2.7
