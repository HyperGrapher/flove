package com.hypergrapher.flove.feature.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.PagerDots
import com.hypergrapher.flove.core.designsystem.PhotoImage
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** The photos of a memory, full screen: swipe between them, pinch to zoom (M11). */
@Composable
fun MemoryPhotosRoute(
    memoryId: String,
    startIndex: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MemoryDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(memoryId) { viewModel.open(memoryId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val photos = state.memory?.photos.orEmpty()
    // The viewer shows the full photos; the detail only signed the small ones (review M11 M5).
    LaunchedEffect(photos) { viewModel.ensureFull(photos.map { it.path }) }
    MemoryPhotosContent(
        photos = photos,
        urls = state.urls,
        startIndex = startIndex,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun MemoryPhotosContent(
    photos: List<MemoryPhoto>,
    urls: Map<String, String>,
    startIndex: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val pagerState =
        rememberPagerState(initialPage = startIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0))) { photos.size }
    var zoomed by remember { mutableStateOf(false) }
    // A swipe to another photo ends any zoom, so the next photo starts at its full size.
    LaunchedEffect(pagerState.currentPage) { zoomed = false }
    Box(modifier.fillMaxSize().background(c.bg)) {
        HorizontalPager(
            state = pagerState,
            // While a photo is zoomed, a drag pans it instead of turning the page.
            userScrollEnabled = !zoomed,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            ZoomablePhoto(
                photo = photos[page],
                urls = urls,
                onZoomed = { zoomed = it },
            )
        }
        Row(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = FloveTheme.spacing.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloveIconButton(
                icon = FloveIcons.X,
                contentDescription = stringResource(DesignR.string.cd_close),
                onClick = onBack,
                filled = true,
                tint = c.onAccent,
            )
            Text(
                stringResource(DesignR.string.char_counter, pagerState.currentPage + 1, photos.size),
                style = FloveTheme.type.small,
                color = c.onAccent,
                modifier = Modifier.padding(start = FloveTheme.spacing.s2),
            )
        }
        if (photos.size > 1) {
            PagerDots(
                count = photos.size,
                selected = pagerState.currentPage,
                modifier =
                    Modifier
                        .align(
                            Alignment.BottomCenter,
                        ).navigationBarsPadding()
                        .padding(bottom = FloveTheme.spacing.s6),
            )
        }
    }
}

/**
 * One photo that zooms between its full size and four times that, pans while zoomed and zooms with a double tap.
 *
 * The gesture loop only takes events that are its own: two fingers, or one finger on a photo that is zoomed in. A single
 * finger at full size stays unconsumed, so the pager turns the page (review M11 H3: `detectTransformGestures` consumed
 * every drag, so swiping between photos did not work).
 */
@Composable
private fun ZoomablePhoto(
    photo: MemoryPhoto,
    urls: Map<String, String>,
    onZoomed: (Boolean) -> Unit,
) {
    var scale by remember { mutableFloatStateOf(MIN_SCALE) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(scale) { onZoomed(scale > MIN_SCALE) }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(Unit) {
                var lastTapAt = NO_TAP
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = 0f
                    var fingers = 1
                    var upAt = down.uptimeMillis
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        fingers = maxOf(fingers, pressed)
                        val pan = event.calculatePan()
                        moved += pan.getDistance()
                        if (pressed >= 2 || scale > MIN_SCALE) {
                            scale = (scale * event.calculateZoom()).coerceIn(MIN_SCALE, MAX_SCALE)
                            offset = clampOffset(offset + pan, scale, size)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        upAt = event.changes.maxOf { it.uptimeMillis }
                    } while (event.changes.any { it.pressed })
                    val isTap = fingers == 1 && moved < viewConfiguration.touchSlop
                    if (isTap && lastTapAt != NO_TAP &&
                        down.uptimeMillis - lastTapAt < viewConfiguration.doubleTapTimeoutMillis
                    ) {
                        scale = if (scale > MIN_SCALE) MIN_SCALE else DOUBLE_TAP_SCALE
                        offset = clampOffset(offset, scale, size)
                        lastTapAt = NO_TAP
                    } else {
                        lastTapAt = if (isTap) upAt else NO_TAP
                    }
                }
            }.graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    ) {
        PhotoImage(
            model = urls[photo.path],
            cacheKey = photoCacheKey(photo.path, full = true),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
    }
}

/** Keeps a zoomed photo on screen: the pan reaches at most half of what the zoom added on each side. */
internal fun clampOffset(
    offset: Offset,
    scale: Float,
    size: IntSize,
): Offset {
    if (scale <= MIN_SCALE) return Offset.Zero
    val maxX = size.width * (scale - MIN_SCALE) / 2f
    val maxY = size.height * (scale - MIN_SCALE) / 2f
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 4f
private const val DOUBLE_TAP_SCALE = 2.5f
private const val NO_TAP = -1L
