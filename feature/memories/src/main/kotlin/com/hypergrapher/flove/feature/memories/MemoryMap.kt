package com.hypergrapher.flove.feature.memories

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.AvatarImage
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveTabBarDefaults
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.PhotoStack
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.map.FloveMap
import com.hypergrapher.flove.core.map.FloveMapState
import com.hypergrapher.flove.core.map.MapContent
import com.hypergrapher.flove.core.map.MapInsets
import com.hypergrapher.flove.core.map.MapPhoto
import com.hypergrapher.flove.core.map.MapScale
import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.premium.PremiumFeature
import com.hypergrapher.flove.core.premium.PremiumTeaser

/** Memories that share a pin at this zoom, newest first. */
internal data class MemorySpot(
    val point: GeoPoint,
    val memories: List<Memory>,
) {
    /** The newest memory names the pin, so it stays the same while the map moves. */
    val id: String get() = memories.first().id

    /** They lie apart, so a closer look opens the pin. */
    val spread: Boolean
        get() = memories.mapNotNull { it.position }.any { GeoMath.metres(it, point) > SAME_SPOT_M }

    companion object {
        const val SAME_SPOT_M = 30.0

        /** Puts memories that would cover each other ([withinM] on the ground) on one pin. */
        fun group(
            memories: List<Memory>,
            withinM: Double,
        ): List<MemorySpot> {
            val spots = mutableListOf<MemorySpot>()
            memories.filter { it.position != null }.sortedByDescending { it.happenedOn }.forEach { memory ->
                val at = checkNotNull(memory.position)
                val near = spots.indexOfFirst { GeoMath.metres(it.point, at) < withinM }
                if (near < 0) {
                    spots += MemorySpot(at, listOf(memory))
                } else {
                    spots[near] = spots[near].copy(memories = spots[near].memories + memory)
                }
            }
            return spots
        }
    }
}

/** Our memories where they happened (M20). A tap on a photo brings up what happened there. */
@Composable
internal fun MemoryMap(
    state: MemoriesUiState,
    onOpenMemory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val map = remember { FloveMapState() }
    val placed = remember(state.memories) { state.memories.orEmpty().filter { it.position != null } }
    // pins are sorted out again only when the zoom has changed by half a step
    val step = (map.zoom * 2).toInt() / 2.0
    val spots =
        remember(placed, step) {
            val lat = placed.firstOrNull()?.position?.lat ?: 0.0
            MemorySpot.group(placed, MapScale.metresPerDp(lat, step) * PIN_DP)
        }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = spots.firstOrNull { spot -> spot.memories.any { it.id == selected } }
    var fitted by remember { mutableStateOf(false) }
    LaunchedEffect(placed.isEmpty()) {
        if (!fitted && placed.isNotEmpty()) {
            map.fit(placed.mapNotNull { it.position }, animate = false)
            fitted = true
        }
    }
    val bottom = FloveTabBarDefaults.contentBottomPadding
    val cardBottom = FloveTabBarDefaults.contentBottomPaddingWithAction
    var card by remember { mutableIntStateOf(0) }
    val covered = if (shown == null) bottom else cardBottom + with(LocalDensity.current) { card.toDp() }
    // the pin steps out from under its card
    LaunchedEffect(shown?.id) { shown?.let { if (!it.spread) map.moveTo(it.point, map.zoom) } }
    val content =
        MapContent(
            photos =
                spots.map { spot ->
                    val cover = spot.memories.firstNotNullOfOrNull { it.cover }
                    MapPhoto(
                        spot.id,
                        spot.memories.first().title,
                        spot.point,
                        cover?.let { photo -> state.urls[photo.smallPath]?.let { AvatarImage(it, photo.smallPath) } },
                        spot.memories.size,
                    )
                },
        )
    Box(modifier) {
        FloveMap(
            map,
            Modifier.fillMaxSize(),
            content,
            MapInsets(bottom = covered.value.toInt(), corner = if (shown == null) ADD_BUTTON_ROOM else 0),
            onTap = { id ->
                val spot = spots.firstOrNull { it.id == id }
                if (spot != null && spot.spread && map.zoom < FloveMapState.MAX_ZOOM - 1) {
                    map.fit(spot.memories.mapNotNull { it.position })
                }
                selected = id.takeIf { it != selected }
            },
        )
        when {
            state.memories != null && placed.isEmpty() -> {
                NothingPlaced(Modifier.align(Alignment.Center).padding(bottom = bottom))
            }

            else -> {
                val animate = rememberAnimationsEnabled()
                AnimatedContent(
                    shown,
                    Modifier.align(Alignment.BottomCenter).padding(bottom = cardBottom),
                    transitionSpec = {
                        if (animate) {
                            (fadeIn() + slideInVertically { it / 2 }) togetherWith
                                (fadeOut() + slideOutVertically { it / 2 })
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    contentKey = { it?.id },
                    label = "spot",
                ) { spot ->
                    if (spot != null) SpotCards(spot, state, onOpenMemory, Modifier.onSizeChanged { card = it.height })
                }
            }
        }
    }
}

/** What happened at the pin, newest first; several can be swiped through. */
@Composable
private fun SpotCards(
    spot: MemorySpot,
    state: MemoriesUiState,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    LazyRow(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        items(spot.memories, key = { it.id }) { memory ->
            val part = if (spot.memories.size == 1) 1f else CARD_PART
            FloveCard(
                Modifier.fillParentMaxWidth(part),
                accent = FloveTheme.colors.violet2,
                onClick = { onOpen(memory.id) },
                padding = spacing.s3,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PhotoStack(memory.photos.size, Modifier.size(FloveTheme.sizes.memoryPhoto)) {
                        CoverPhoto(photo = memory.cover, urls = state.urls, contentDescription = memory.title)
                    }
                    Spacer(Modifier.width(spacing.s4))
                    MemoryText(memory, state, Modifier.weight(1f))
                }
            }
        }
    }
}

/** What the map would be, for couples without Premium. What they placed before is kept. */
@Composable
internal fun PlacesTeaser(
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.screen)
            .padding(top = spacing.s4, bottom = FloveTabBarDefaults.contentBottomPaddingWithAction),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s4),
    ) {
        SceneArt(Scene.Pins, size = FloveTheme.sizes.sceneEmpty)
        PremiumTeaser(PremiumFeature.MemoryPlaces, onOpenPremium)
    }
}

@Composable
private fun NothingPlaced(modifier: Modifier = Modifier) {
    val spacing = FloveTheme.spacing
    FloveCard(modifier.padding(spacing.s6), FloveCardVariant.Large, accent = FloveTheme.colors.rose) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            SceneArt(Scene.Pins, size = FloveTheme.sizes.sceneCard)
            Text(
                stringResource(R.string.memories_places_empty),
                style = FloveTheme.type.section,
                color = FloveTheme.colors.text,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.memories_places_empty_hint),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Pins closer than this on the screen become one. */
private const val PIN_DP = 52.0

/** The add button and the edge beside it, in dp. */
private const val ADD_BUTTON_ROOM = 88

/** The next card looks around the corner. */
private const val CARD_PART = 0.88f
