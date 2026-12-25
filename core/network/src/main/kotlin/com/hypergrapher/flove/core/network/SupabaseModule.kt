package com.hypergrapher.flove.core.network

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** Holds the backend client, or null when the build has no keys. */
class FloveSupabase(
    val config: FloveBackendConfig,
    val client: SupabaseClient?,
)

internal fun createFloveClient(config: FloveBackendConfig): SupabaseClient =
    createSupabaseClient(supabaseUrl = config.url, supabaseKey = config.publishableKey) {
        install(Auth)
        install(Postgrest)
        install(Realtime)
        install(Storage)
        install(Functions)
    }

@Module
@InstallIn(SingletonComponent::class)
object SupabaseModule {
    @Provides
    @Singleton
    fun provideFloveSupabase(config: FloveBackendConfig): FloveSupabase {
        val client = if (config.isConfigured) createFloveClient(config) else null
        client?.let { FloveSessionGate.awaitReady = { it.awaitSessionLoaded() } }
        return FloveSupabase(config, client)
    }
}

@Module
@InstallIn(SingletonComponent::class)
@Suppress("TooManyFunctions") // one per data source
abstract class DataSourceBindingsModule {
    @dagger.Binds
    abstract fun auth(impl: SupabaseAuthDataSource): AuthDataSource

    @dagger.Binds
    abstract fun profile(impl: SupabaseProfileDataSource): ProfileDataSource

    @dagger.Binds
    abstract fun couple(impl: SupabaseCoupleDataSource): CoupleDataSource

    @dagger.Binds
    abstract fun pairing(impl: SupabasePairingDataSource): PairingDataSource

    @dagger.Binds
    abstract fun devPartner(impl: SupabaseDevPartnerDataSource): DevPartnerDataSource

    @dagger.Binds
    abstract fun questions(impl: SupabaseQuestionsDataSource): QuestionsDataSource

    @dagger.Binds
    abstract fun rituals(impl: SupabaseRitualsDataSource): RitualsDataSource

    @dagger.Binds
    abstract fun streak(impl: SupabaseStreakDataSource): StreakDataSource

    @dagger.Binds
    abstract fun premium(impl: SupabasePremiumDataSource): PremiumDataSource

    @dagger.Binds
    abstract fun storage(impl: SupabaseStorageDataSource): StorageDataSource

    @dagger.Binds
    abstract fun feed(impl: SupabaseFeedDataSource): FeedDataSource

    @dagger.Binds
    abstract fun memories(impl: SupabaseMemoriesDataSource): MemoriesDataSource

    @dagger.Binds
    abstract fun songs(impl: SupabaseSongsDataSource): SongsDataSource

    @dagger.Binds
    abstract fun musicAccount(impl: SupabaseMusicAccountDataSource): MusicAccountDataSource

    @dagger.Binds
    abstract fun listen(impl: SupabaseListenDataSource): ListenDataSource

    @dagger.Binds
    abstract fun listenRoom(impl: SupabaseListenRoomDataSource): ListenRoomDataSource

    @dagger.Binds
    abstract fun rounds(impl: SupabaseRoundsDataSource): RoundsDataSource

    @dagger.Binds
    abstract fun letters(impl: SupabaseLettersDataSource): LettersDataSource

    @dagger.Binds
    abstract fun calendar(impl: SupabaseCalendarDataSource): CalendarDataSource

    @dagger.Binds
    abstract fun games(impl: SupabaseGamesDataSource): GamesDataSource

    @dagger.Binds
    abstract fun extras(impl: SupabaseExtrasDataSource): ExtrasDataSource

    @dagger.Binds
    abstract fun location(impl: SupabaseLocationDataSource): LocationDataSource

    @dagger.Binds
    abstract fun gamesRoom(impl: SupabaseGamesRoomDataSource): GamesRoomDataSource

    @dagger.Binds
    abstract fun realtime(impl: SupabaseRealtimeDataSource): RealtimeDataSource

    @dagger.Binds
    abstract fun push(impl: SupabasePushDataSource): PushDataSource
}

/**
 * Waits (a few seconds at most) until the auth library has loaded the stored session, e.g. after the background.
 *
 * The library unloads the session when the app leaves the screen and loads it again only when it returns. A push, a
 * widget or a background job needs it in between, so if nobody is loading it, it is loaded here (M18).
 */
internal suspend fun SupabaseClient.awaitSessionLoaded() {
    if (auth.sessionStatus.value !is SessionStatus.Initializing) return
    // a start of the app loads it by itself in a moment; two loads could both refresh the same token
    withTimeoutOrNull(SESSION_GRACE) { auth.sessionStatus.first { it !is SessionStatus.Initializing } }
    reload.withLock {
        if (auth.sessionStatus.value is SessionStatus.Initializing && !auth.isAutoRefreshRunning) auth.loadFromStorage()
    }
    withTimeoutOrNull(SESSION_WAIT) { auth.sessionStatus.first { it !is SessionStatus.Initializing } }
}

private val reload = Mutex()
private val SESSION_GRACE = 1.seconds
private val SESSION_WAIT = 5.seconds
