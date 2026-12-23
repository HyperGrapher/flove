package com.hypergrapher.flove.core.designsystem

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The lake of the heroes (`home_hero_bg`), decoded once and kept as long as the process lives (review design polish
 * M2): Home, the lake cards and Welcome draw the same bitmap, and coming back to a page decodes nothing.
 */
object HeroPicture {
    @Volatile
    private var kept: ImageBitmap? = null

    /** The picture, decoded on the caller's thread if nobody did so before. Screenshot tests call it up front. */
    @Synchronized
    fun load(resources: Resources): ImageBitmap =
        kept ?: BitmapFactory.decodeResource(resources, R.drawable.home_hero_bg).asImageBitmap().also { kept = it }

    /** The picture if it is there already, without waiting. */
    internal fun peek(): ImageBitmap? = kept
}

/** The hero picture, decoded off the main thread on first use; null until it is ready. */
@Composable
internal fun rememberHeroPicture(): ImageBitmap? {
    val resources = LocalContext.current.resources
    val picture by produceState(HeroPicture.peek(), resources) {
        if (value == null) value = withContext(Dispatchers.IO) { HeroPicture.load(resources) }
    }
    return picture
}
