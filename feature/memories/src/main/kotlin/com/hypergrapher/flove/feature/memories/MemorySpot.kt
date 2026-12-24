package com.hypergrapher.flove.feature.memories

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.GlassSurface
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.map.FloveMapState
import com.hypergrapher.flove.core.map.MapPicker
import com.hypergrapher.flove.core.model.location.GeoPoint
import kotlinx.coroutines.launch

/** The editor's row that puts a memory on the map (M20). Without Premium it leads there; a spot from before stays. */
@Composable
internal fun SpotRow(
    set: Boolean,
    premium: Boolean,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    ListGroup(Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4)) {
        ListRow(
            stringResource(R.string.memory_spot),
            icon = FloveIcons.MapPin,
            tint = FloveTheme.colors.rose,
            subtitle = stringResource(if (set) R.string.memory_spot_set else R.string.memory_spot_hint),
            divider = false,
            onClick = onPick,
            trailing =
                when {
                    set -> {
                        { FloveIconButton(FloveIcons.X, stringResource(R.string.memory_spot_remove), onRemove) }
                    }

                    !premium -> {
                        {
                            FlovePill(
                                stringResource(R.string.memory_spot_premium),
                                tone = FlovePillTone.Premium,
                                icon = FloveIcons.Crown,
                            )
                        }
                    }

                    else -> {
                        null
                    }
                },
        )
    }
}

@Composable
internal fun SpotPickerRoute(
    viewModel: MemoryEditorViewModel,
    onPicked: (GeoPoint) -> Unit,
    onBack: () -> Unit,
) {
    val map = remember { FloveMapState() }
    val scope = rememberCoroutineScope()
    var locating by remember { mutableStateOf(false) }

    fun goHere() {
        locating = true
        scope.launch {
            viewModel.here()?.let { map.moveTo(it) }
            locating = false
        }
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answer ->
            if (answer.values.any { it }) goHere()
        }
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { viewModel.pickerStart()?.let { map.moveTo(it, animate = false) } }
    SpotPickerContent(
        map,
        locating,
        // asks once; when the answer is already known the system replies at once
        onHere = {
            permission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        },
        onPick = { onPicked(map.centre) },
        onBack = onBack,
    )
}

/** The whole screen is the map; the pin stands still in the middle. */
@Composable
fun SpotPickerContent(
    map: FloveMapState,
    locating: Boolean,
    onHere: () -> Unit,
    onPick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    Column(modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        FloveTopBar(stringResource(R.string.memory_spot_title), onBack = onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            MapPicker(map, FloveIcons.Heart, Modifier.fillMaxSize(), color = c.rose)
            GlassSurface(
                Modifier.align(Alignment.TopEnd).padding(spacing.s3).border(1.dp, c.line2, CircleShape),
                CircleShape,
            ) {
                FloveButton(
                    stringResource(R.string.memory_spot_here),
                    onHere,
                    variant = FloveButtonVariant.Ghost,
                    size = FloveButtonSize.Small,
                    leadingIcon = FloveIcons.LocateFixed,
                    loading = locating,
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.screen, vertical = spacing.s3),
        ) {
            Text(
                stringResource(R.string.memory_spot_move),
                Modifier.fillMaxWidth().padding(bottom = spacing.s3),
                style = FloveTheme.type.small,
                color = c.text2,
                textAlign = TextAlign.Center,
            )
            FloveButton(
                stringResource(R.string.memory_spot_pick),
                onPick,
                Modifier.fillMaxWidth(),
                size = FloveButtonSize.Large,
                enabled = map.zoom > FloveMapState.FAR + 1,
            )
        }
    }
}
