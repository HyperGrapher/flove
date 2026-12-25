package com.hypergrapher.flove.core.data

import android.content.Context
import android.media.AudioManager
import android.view.accessibility.AccessibilityManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/** Whether Flove may start a sound that nobody tapped for. */
fun interface QuietPhone {
    fun allowsSound(): Boolean
}

/** Not on silent or vibrate, not over music of any app, and not over TalkBack, which speaks. */
class DeviceQuietPhone
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : QuietPhone {
        override fun allowsSound(): Boolean {
            val audio = context.getSystemService(AudioManager::class.java) ?: return false
            val reader = context.getSystemService(AccessibilityManager::class.java)
            return audio.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
                !audio.isMusicActive &&
                reader?.isTouchExplorationEnabled != true
        }
    }

@Module
@InstallIn(SingletonComponent::class)
interface QuietPhoneModule {
    @Binds
    fun quietPhone(impl: DeviceQuietPhone): QuietPhone
}
