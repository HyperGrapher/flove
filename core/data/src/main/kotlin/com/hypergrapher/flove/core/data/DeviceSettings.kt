package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.database.ProfileDao
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.ProfileDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** The phone's language (as the app shows it) and time zone. A seam so tests can change them. */
interface DeviceSettings {
    /** "de" or "en": the app language; everything that is not German falls back to English. */
    val language: String

    /** An IANA zone id such as "Europe/Berlin". */
    val timezoneId: String
}

@Singleton
class SystemDeviceSettings
    @Inject
    constructor() : DeviceSettings {
        override val language: String get() = if (Locale.getDefault().language == "de") "de" else "en"
        override val timezoneId: String get() = ZoneId.systemDefault().id
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class DeviceSettingsModule {
    @Binds
    abstract fun deviceSettings(impl: SystemDeviceSettings): DeviceSettings
}

/**
 * Tells the server which language and time zone this phone uses (review H1). The couple's day and the language of
 * the questions follow it. It runs after every start and sign-in, and only calls the server when the profile in Room
 * (which a refresh just brought up to date) differs from the phone.
 */
@Singleton
class DeviceSettingsSync
    @Inject
    constructor(
        private val session: SessionRepository,
        private val dao: ProfileDao,
        private val source: ProfileDataSource,
        private val device: DeviceSettings,
    ) {
        /** True when the server was told something new (the questions and the couple's day may have changed). */
        suspend fun sync(): Outcome<Boolean> {
            val userId =
                (session.state.value as? SessionState.SignedIn)?.userId
                    ?: return Outcome.Failure(FloveError.Unauthorized)
            val mine = dao.observe(userId).first()
            val language = device.language
            val zone = device.timezoneId
            val upToDate = mine == null || (mine.locale == language && mine.timezone == zone)
            if (mine == null || upToDate) return Outcome.Success(false)
            return when (val sent = runCatchingFlove { source.setLocaleAndTimezone(language, zone) }) {
                is Outcome.Success -> {
                    dao.upsert(mine.copy(locale = language, timezone = zone))
                    Outcome.Success(true)
                }

                is Outcome.Failure -> {
                    sent
                }
            }
        }
    }
