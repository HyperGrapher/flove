package com.hypergrapher.flove.core.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.model.location.GeoPoint
import kotlinx.coroutines.delay

/**
 * What draws the map itself. MapLibre needs OpenGL, which screenshot tests and the component gallery do not have; they
 * provide [MapSketch] instead.
 */
typealias MapSurface = @Composable (FloveMapState, MapContent, MapInsets, (String) -> Unit, Modifier) -> Unit

val LocalMapSurface = staticCompositionLocalOf<MapSurface> { { s, c, i, tap, m -> MapLibreSurface(s, c, i, tap, m) } }

/**
 * The map (docs/design/06-location.md §6): dark, calm, with our faces, our places and our memories on it. New positions
 * glide to where they are. Without a connection it says so, and the screen around it goes on working. The credit of the
 * map's makers stays in sight above whatever covers the bottom ([insets]).
 */
@Composable
fun FloveMap(
    state: FloveMapState,
    modifier: Modifier = Modifier,
    content: MapContent = MapContent(),
    insets: MapInsets = MapInsets(),
    onTap: (String) -> Unit = {},
) {
    val c = FloveTheme.colors
    val animate = rememberAnimationsEnabled()
    val gliding = glidingFaces(content.faces, animate)
    Box(modifier.clipToBounds().background(c.bg)) {
        LocalMapSurface.current(state, content.copy(faces = gliding), insets, onTap, Modifier.fillMaxSize())
        Text(
            stringResource(R.string.map_attribution),
            Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = AttributionStart,
                    end = insets.corner.dp,
                    bottom =
                        insets.bottom.dp + FloveTheme.spacing.s2,
                ),
            style = FloveTheme.type.tiny,
            color = c.text3,
        )
        AnimatedVisibility(
            state.status == MapStatus.Failed,
            Modifier
                .align(Alignment.Center)
                .padding(top = insets.top.dp, bottom = insets.bottom.dp)
                .padding(FloveTheme.spacing.s6),
            enter = if (animate) fadeIn() + scaleIn(initialScale = 0.94f) else EnterTransition.None,
            exit = if (animate) fadeOut() else ExitTransition.None,
        ) { MapUnavailable() }
    }
}

/** The card in place of a map that does not load. */
@Composable
fun MapUnavailable(modifier: Modifier = Modifier) {
    FloveCard(
        modifier.widthIn(max = CardWidth),
        variant = FloveCardVariant.Large,
        accent = FloveTheme.colors.sky,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        ) {
            SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneSmall)
            Text(
                stringResource(R.string.map_unavailable),
                style = FloveTheme.type.section,
                color = FloveTheme.colors.text,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.map_unavailable_hint),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Faces that move glide there; a face that appears is there at once. */
@Composable
private fun glidingFaces(
    faces: List<MapFace>,
    animate: Boolean,
): List<MapFace> {
    var shown by remember { mutableStateOf(faces.associate { it.id to it.point }) }
    val target by rememberUpdatedState(faces.associate { it.id to it.point })
    LaunchedEffect(target, animate) {
        val from = shown
        val to = target
        if (!animate || to.none { (id, point) -> from[id] != null && from[id] != point }) {
            shown = to
            return@LaunchedEffect
        }
        val progress = Animatable(0f)
        progress.animateTo(1f, tween(GLIDE_MS, easing = FloveMotion.standard)) {
            val t = value.toDouble()
            shown =
                to.mapValues { (id, end) ->
                    val start = from[id] ?: end
                    GeoPoint(start.lat + (end.lat - start.lat) * t, start.lng + (end.lng - start.lng) * t)
                }
        }
        shown = to
    }
    return faces.map { it.copy(point = shown[it.id] ?: it.point) }
}

/** Gives a map that never answers up after a while; it may still come later. */
@Composable
internal fun GiveUpLoading(state: FloveMapState) {
    LaunchedEffect(state) {
        delay(GIVE_UP_MS)
        if (state.status == MapStatus.Loading) state.status = MapStatus.Failed
    }
}

private const val GLIDE_MS = 1400
private const val GIVE_UP_MS = 15_000L
private val CardWidth = 300.dp

/** Beside MapLibre's own (i) button. */
private val AttributionStart = 38.dp
