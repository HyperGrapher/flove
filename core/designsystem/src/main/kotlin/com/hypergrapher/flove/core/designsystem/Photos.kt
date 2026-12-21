package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * A cropped photo that fills [modifier]. [model] is a signed URL (or a local file) and [cacheKey] the storage path, so
 * the image cache survives the URL changing (docs/design/01-architecture.md §7). While [model] is null a [SkeletonBox]
 * stands in, never a blank gap; a photo that fails to load keeps the skeleton too.
 */
@Composable
fun PhotoImage(
    model: Any?,
    cacheKey: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    shape: Shape = RectangleShape,
    contentScale: ContentScale = ContentScale.Crop,
) {
    if (model == null) {
        SkeletonBox(modifier, shape)
        return
    }
    val context = LocalContext.current
    val request =
        remember(model, cacheKey) {
            ImageRequest
                .Builder(context)
                .data(model)
                .memoryCacheKey(cacheKey)
                .diskCacheKey(cacheKey)
                .crossfade(true)
                .build()
        }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier.clip(shape),
    )
}

/** The small close mark on a photo tile that can be removed: a 24 dp dark disc with an "×". */
@Composable
fun PhotoRemoveButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Box(
        modifier
            .size(24.dp)
            .background(c.bg.copy(alpha = 0.8f), CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(FloveIcons.X, contentDescription = null, tint = c.text, modifier = Modifier.size(14.dp))
    }
}
