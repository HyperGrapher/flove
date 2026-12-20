package com.hypergrapher.flove.feature.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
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
    MemoryPhotosContent(
        photos = state.memory?.photos.orEmpty(),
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

/** One photo that zooms between its full size and four times that, and pans while zoomed. */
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
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                    offset = if (scale > MIN_SCALE) offset + pan else Offset.Zero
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
            cacheKey = photo.path,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
    }
}

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 4f
