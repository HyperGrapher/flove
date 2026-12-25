package com.hypergrapher.flove.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.database.FloveDatabase
import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.testing.FakeAuthDataSource
import com.hypergrapher.flove.core.testing.FakeCalendarDataSource
import com.hypergrapher.flove.core.testing.FakeCoupleDataSource
import com.hypergrapher.flove.core.testing.FakeDevPartnerDataSource
import com.hypergrapher.flove.core.testing.FakeDeviceSettings
import com.hypergrapher.flove.core.testing.FakeExtrasDataSource
import com.hypergrapher.flove.core.testing.FakeFeedDataSource
import com.hypergrapher.flove.core.testing.FakeGamesDataSource
import com.hypergrapher.flove.core.testing.FakeGamesRoomDataSource
import com.hypergrapher.flove.core.testing.FakeHumQueue
import com.hypergrapher.flove.core.testing.FakeHumSpeaker
import com.hypergrapher.flove.core.testing.FakeLettersDataSource
import com.hypergrapher.flove.core.testing.FakeListenDataSource
import com.hypergrapher.flove.core.testing.FakeListenRoomDataSource
import com.hypergrapher.flove.core.testing.FakeLocationDataSource
import com.hypergrapher.flove.core.testing.FakeMediaSound
import com.hypergrapher.flove.core.testing.FakeMemoriesDataSource
import com.hypergrapher.flove.core.testing.FakeMemoryFileCleanup
import com.hypergrapher.flove.core.testing.FakeMemoryUploadQueue
import com.hypergrapher.flove.core.testing.FakeMicrophone
import com.hypergrapher.flove.core.testing.FakeMusicAccountDataSource
import com.hypergrapher.flove.core.testing.FakePairingDataSource
import com.hypergrapher.flove.core.testing.FakePhotoEncoder
import com.hypergrapher.flove.core.testing.FakePremiumDataSource
import com.hypergrapher.flove.core.testing.FakeProfileDataSource
import com.hypergrapher.flove.core.testing.FakeQuestionsDataSource
import com.hypergrapher.flove.core.testing.FakeRealtimeDataSource
import com.hypergrapher.flove.core.testing.FakeRitualsDataSource
import com.hypergrapher.flove.core.testing.FakeRoundsDataSource
import com.hypergrapher.flove.core.testing.FakeSongsDataSource
import com.hypergrapher.flove.core.testing.FakeSpotifyRemote
import com.hypergrapher.flove.core.testing.FakeStorageDataSource
import com.hypergrapher.flove.core.testing.FakeStreakDataSource
import com.hypergrapher.flove.core.testing.FakeTune
import com.hypergrapher.flove.core.testing.FakeUserPreferences
import com.hypergrapher.flove.core.testing.TestClock
import com.hypergrapher.flove.core.testing.inMemoryFloveDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

class FakeLocalCache(
    private val database: FloveDatabase,
) : LocalCache {
    var clearCalls = 0

    override suspend fun clear() {
        clearCalls++
        database.clearAllTables()
    }
}

class FakeForeground(
    initial: Boolean = true,
) : ForegroundState {
    val state = MutableStateFlow(initial)
    override val isForeground = state
}

val ME = Profile(id = "me", displayName = "Ada")
val PARTNER = Profile(id = "partner", displayName = "Deniz")
val COUPLE =
    CoupleSnapshot(
        Couple("couple1", "Europe/Berlin", 0, LocalDate.of(2024, 5, 1), true, PremiumSource.None, null),
        partnerId = "partner",
    )

/** Everything a data-layer test needs, wired with fakes and an in-memory Room. */
class DataTestEnv(
    val scope: CoroutineScope,
    signedIn: Boolean = true,
    /** The session state at the start, when a test needs the cold start (`Unknown`) rather than signed in or out. */
    startState: SessionState? = null,
) {
    val context: Context = ApplicationProvider.getApplicationContext()
    val db = inMemoryFloveDatabase(context)
    val auth = FakeAuthDataSource(startState ?: if (signedIn) SessionState.SignedIn(ME.id) else SessionState.SignedOut)
    val profileSource =
        FakeProfileDataSource().apply {
            profiles[ME.id] = ME
            profiles[PARTNER.id] = PARTNER
            me = ME.id
        }
    val coupleSource = FakeCoupleDataSource()
    val feedSource = FakeFeedDataSource()
    val realtimeSource = FakeRealtimeDataSource()
    val pairingSource = FakePairingDataSource()
    val storageSource = FakeStorageDataSource()
    val preferences = FakeUserPreferences()
    val clock = TestClock()
    val cache = FakeLocalCache(db)
    val foreground = FakeForeground()

    val session = SessionRepository(auth, cache, preferences, scope)
    val couples =
        CoupleRepository(session, db.coupleDao(), db.profileDao(), coupleSource, profileSource) { coupleGone() }
    val profiles = ProfileRepository(session, couples, db.profileDao(), profileSource)
    val questionsSource = FakeQuestionsDataSource(ME.id, PARTNER.id)
    val questions = QuestionsRepository(db.questionsDao(), questionsSource, session, preferences)
    val ritualsSource = FakeRitualsDataSource()
    val rituals = RitualsRepository(ritualsSource, db.ritualsDao(), session, scope)
    val memoriesSource = FakeMemoriesDataSource(ME.id)
    val memoryFiles = FakeMemoryFileCleanup()
    val memories = MemoriesRepository(memoriesSource, storageSource, memoryFiles, db.memoriesDao(), session, scope)
    val lettersSource = FakeLettersDataSource(ME.id)
    val letters =
        LettersRepository(
            lettersSource,
            storageSource,
            FakePhotoEncoder(),
            db.lettersDao(),
            session,
            couples,
            questions,
            context,
            scope,
        )
    val calendarSource = FakeCalendarDataSource()
    val calendar = CalendarRepository(calendarSource, db.calendarDao(), profiles, session, clock, scope)
    val uploadQueue = FakeMemoryUploadQueue()
    val uploads = MemoryUploads(context, uploadQueue, couples, memories)
    val gamesSource = FakeGamesDataSource()
    val gamesRoom = FakeGamesRoomDataSource()
    val extrasSource = FakeExtrasDataSource()
    var gameRetries = 0
    val games = GamesRepository(gamesSource, db.gamesDao(), session, couples, clock) { gameRetries++ }
    val extras = ExtrasRepository(extrasSource, db.gamesDao(), session, games, clock)
    val devPartner =
        DevPartnerRepository(session, couples, profiles, FakeDevPartnerDataSource(), storageSource, FakeTune)
    val premium = PremiumRepository(couples, FakePremiumDataSource(), devPartner, clock)
    val locationSource = FakeLocationDataSource()

    /** What the phone does with every answer about location; empty unless a test adds to it. */
    val locationListeners = mutableSetOf<LocationListener>()

    /** How often a stop asked to be sent once online. */
    var wishRetries = 0
    val location =
        LocationRepository(locationSource, db.gamesDao(), session, couples, premium, clock, { locationListeners }) {
            wishRetries++
        }

    private fun coupleGone(): Set<CoupleGoneHook> = setOf(location)

    var soundAllowed = true
    val songsSource = FakeSongsDataSource(ME.id)
    val songs = SongsRepository(songsSource, db.songsDao(), session, preferences, clock, couples, scope)
    val roundsSource = FakeRoundsDataSource(ME.id, PARTNER.id, clock)
    val rounds = RoundsRepository(roundsSource, storageSource, db.gamesDao(), session, games, songs, clock)
    val who = WhoRepository(roundsSource, db.gamesDao(), session, games, clock)
    val secretSongs = SecretSongs()
    val mediaSound = FakeMediaSound()
    val clipPlayer by lazy { ClipPlayer(spotify, playback, secretSongs, mediaSound, clock, scope) }
    val humQueue = FakeHumQueue()
    val humUploads = HumUploads(context, humQueue, roundsSource, storageSource, rounds, session, clock)
    val microphone = FakeMicrophone()
    val humSpeaker = FakeHumSpeaker()
    val humPlayer by lazy { HumPlayer(humSpeaker, signedUrls, scope) }
    val spotify = FakeSpotifyRemote(clock = clock)
    val playback by lazy {
        PlaybackController(
            spotify,
            spotifyApp,
            preferences,
            songs,
            { soundAllowed },
            secretSongs,
            foreground,
            clock,
            scope,
        )
    }
    var spotifyApp = SpotifyApp("client", "flove-spotify://callback")
    val musicAccounts = FakeMusicAccountDataSource()
    val spotifyAccount by lazy {
        SpotifyAccountRepository(
            musicAccounts,
            songs,
            spotifyApp,
            preferences,
            session,
            FakeDeviceSettings(),
            secretSongs,
            clock,
            scope,
        )
    }
    val listenSource = FakeListenDataSource(ME.id, clock)
    val listenRoom = FakeListenRoomDataSource()
    val serverClock = ServerClock(clock)

    /** A test with virtual time gives it here, because Room answers in real time. */
    var listenCouple: CurrentCouple = couples
    val listen by lazy {
        ListenTogether(listenSource, listenRoom, serverClock, session, listenCouple, foreground, scope)
    }

    /** A call or another app took the sound away from Spotify. */
    var soundTaken = false
    val inStep by lazy {
        InStep(
            listen,
            spotify,
            playback,
            clipPlayer,
            mediaSound,
            { soundTaken },
            serverClock,
            clock,
            foreground,
            scope,
        )
    }
    val gamesLive = GamesLive(gamesRoom, games, session, couples, foreground, scope)
    val feed by lazy {
        FeedRepository(
            db.feedEventDao(),
            db.feedStateDao(),
            feedSource,
            questions,
            rituals,
            memories,
            letters,
            calendar,
            games,
            extras,
            location,
            songs,
            rounds,
            who,
            listen,
            session,
            couples,
            clock,
            scope,
        )
    }
    val streakSource = FakeStreakDataSource()
    val streak = StreakRepository(streakSource, session, couples, db.feedEventDao(), preferences, scope)
    val dispatcher by lazy { SyncDispatcher(emptyMap(), couples, feed) }
    val celebration = PairingCelebration()
    val pairing = PairingRepository(session, couples, profiles, pairingSource, realtimeSource, preferences, celebration)
    val signedUrls = SignedUrls(storageSource, clock)
    val uploader = AvatarUploader(session, profiles, storageSource)

    val widgetData =
        WidgetDataRepository(
            db.profileDao(),
            db.coupleDao(),
            db.questionsDao(),
            db.widgetDao(),
            preferences,
            session,
            couples,
            questions,
            rituals,
            calendar,
        )

    fun close() {
        // Stops the app-scoped flows (feed snapshot). The in-memory database is not closed: ViewModel scopes of the
        // tests are never cleared, and their last queries would hit a closed pool (same reason as commit 4829a54).
        scope.coroutineContext[kotlinx.coroutines.Job]?.children?.forEach { it.cancel() }
    }
}
