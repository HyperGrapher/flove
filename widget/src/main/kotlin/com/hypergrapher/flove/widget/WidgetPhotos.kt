package com.hypergrapher.flove.widget

import android.content.Context
import androidx.compose.ui.graphics.asImageBitmap
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetPerson
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The two profile photos for the widgets, from the image cache the app fills anyway (keyed by the storage path), or the
 * network when they are not in it. Without either the initial stays.
 */
@Singleton
class WidgetPhotos
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val urls: SignedUrls,
    ) {
        suspend fun load(
            board: WidgetBoard,
            show: (FacePhotos) -> Unit,
        ) {
            val together = board as? WidgetBoard.Together ?: return
            val me = photo(together.me)
            show(FacePhotos(me = me))
            show(FacePhotos(me, photo(together.partner)))
        }

        private suspend fun photo(person: WidgetPerson) =
            person.avatarPath?.let { path ->
                (fetch(path, url = null) ?: urls.avatar(path)?.let { fetch(path, it) })?.asImageBitmap()
            }

        /** Without a [url] only the cache is asked. A software bitmap: it is drawn into another picture. */
        private suspend fun fetch(
            path: String,
            url: String?,
        ) = (
            SingletonImageLoader.get(context).execute(
                ImageRequest
                    .Builder(context)
                    .data(url ?: "$CACHE_ONLY$path")
                    .diskCacheKey(path)
                    .networkCachePolicy(if (url == null) CachePolicy.DISABLED else CachePolicy.ENABLED)
                    .size(SIZE)
                    .allowHardware(false)
                    .build(),
            ) as? SuccessResult
        )?.image?.toBitmap()

        private companion object {
            const val SIZE = 180

            /** Never requested: a name for the image while the network is off. */
            const val CACHE_ONLY = "https://localhost/"
        }
    }
