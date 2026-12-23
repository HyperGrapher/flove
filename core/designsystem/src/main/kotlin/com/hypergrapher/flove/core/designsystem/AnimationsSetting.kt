package com.hypergrapher.flove.core.designsystem

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether animations are on for the whole app, provided once at the root (review M19 M3). Null where nobody provides it
 * (previews, screenshot tests); [rememberAnimationsEnabled] then reads the setting once.
 */
val LocalAnimationsEnabled = compositionLocalOf<Boolean?> { null }

/**
 * The system's "remove animations" setting (animator duration scale 0) as a live state: an app that stays in memory
 * notices the change without its screens being rebuilt. [start] and [stop] follow the activity.
 */
class AnimationsSetting(
    private val resolver: ContentResolver,
) {
    var enabled by mutableStateOf(read(resolver))
        private set

    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled = read(resolver)
            }
        }

    fun start() {
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        // it may have changed while nobody was watching
        enabled = read(resolver)
    }

    fun stop() = resolver.unregisterContentObserver(observer)

    internal companion object {
        fun read(resolver: ContentResolver): Boolean =
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}
