package com.hypergrapher.flove.core.testing

import android.content.Context
import com.hypergrapher.flove.core.data.AccountRepository
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.data.ClipPlayer
import com.hypergrapher.flove.core.data.CoupleGoneHook
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.CoupleSettings
import com.hypergrapher.flove.core.data.DevPartnerRepository
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.data.Farewell
import com.hypergrapher.flove.core.data.FeedRepository
import com.hypergrapher.flove.core.data.GamePeopleSource
import com.hypergrapher.flove.core.data.GamesLive
import com.hypergrapher.flove.core.data.GamesRepository
import com.hypergrapher.flove.core.data.HumPlayer
import com.hypergrapher.flove.core.data.HumUploads
import com.hypergrapher.flove.core.data.InStep
import com.hypergrapher.flove.core.data.LettersRepository
import com.hypergrapher.flove.core.data.ListenTogether
import com.hypergrapher.flove.core.data.LocalCache
import com.hypergrapher.flove.core.data.LocationListener
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.MemoriesRepository
import com.hypergrapher.flove.core.data.MemoryUploads
import com.hypergrapher.flove.core.data.PairingCelebration
import com.hypergrapher.flove.core.data.PairingRepository
import com.hypergrapher.flove.core.data.PlaybackController
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.PushRepository
import com.hypergrapher.flove.core.data.QuestionsRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.data.RoundsRepository
import com.hypergrapher.flove.core.data.SecretSongs
import com.hypergrapher.flove.core.data.ServerClock
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.data.SpotifyAccountRepository
import com.hypergrapher.flove.core.data.SpotifyApp
import com.hypergrapher.flove.core.data.WhoRepository
import com.hypergrapher.flove.core.data.WidgetDataRepository
import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import java.time.LocalDate

/** Me and my partner as the feature tests know them. */
val TEST_ME = Profile(id = "me", displayName = "Ada")
val TEST_PARTNER = Profile(id = "partner", displayName = "Deniz")
val TEST_COUPLE =
    CoupleSnapshot(
        Couple("couple1", "Europe/Berlin", 0, LocalDate.of(2025, 10, 30), true, PremiumSource.None, null),
        partnerId = TEST_PARTNER.id,
    )

/** Repositories on fakes and an in-memory Room, for view model tests of the features. */
class FeatureEnv(
    context: Context,
    private val scope: CoroutineScope,
    me: Profile = TEST_ME,
    signedIn: Boolean = true,
) {
    val db = inMemoryFloveDatabase(context)
    val auth = FakeAuthDataSource(if (signedIn) SessionState.SignedIn(me.id) else SessionState.SignedOut)
    val profileSource =
        FakeProfileDataSource().apply {
            profiles[me.id] = me
            profiles[TEST_PARTNER.id] = TEST_PARTNER
            this.me = me.id
        }
    val coupleSource = FakeCoupleDataSource()
    val pairingSource = FakePairingDataSource()
    val storageSource = FakeStorageDataSource()
    val devPartnerSource = FakeDevPartnerDataSource()
    val questionsSource = FakeQuestionsDataSource(me.id, TEST_PARTNER.id)
    val feedSource = FakeFeedDataSource()
    val premiumSource = FakePremiumDataSource()
    val pushSource = FakePushDataSource()
    val realtimeSource = FakeRealtimeDataSource()
    val preferences = FakeUserPreferences()
    val clock = TestClock()
    private val cache =
        object : LocalCache {
            override suspend fun clear() = db.clearAllTables()
        }

    val session = SessionRepository(auth, cache, preferences, scope)
    val couples =
        CoupleRepository(session, db.coupleDao(), db.profileDao(), coupleSource, profileSource) { coupleGone() }
    val profiles = ProfileRepository(session, couples, db.profileDao(), profileSource)
    val celebration = PairingCelebration()
    val pairing = PairingRepository(session, couples, profiles, pairingSource, realtimeSource, preferences, celebration)
    val accountSource = FakeAccountDataSource()
    val farewell = Farewell()
    val account = AccountRepository(auth, accountSource, session, farewell)
    val signedUrls = SignedUrls(storageSource, clock)
    val devPartner = DevPartnerRepository(session, couples, profiles, devPartnerSource, storageSource, FakeTune)
    val premium = PremiumRepository(couples, premiumSource, devPartner, clock)
    val push = PushRepository(pushSource)
    val questions = QuestionsRepository(db.questionsDao(), questionsSource, session, preferences)
    val ritualsSource = FakeRitualsDataSource()
    val rituals = RitualsRepository(ritualsSource, db.ritualsDao(), session, scope)
    val memoriesSource = FakeMemoriesDataSource(me.id)
    val memoryFiles = FakeMemoryFileCleanup()
    val memories = MemoriesRepository(memoriesSource, storageSource, memoryFiles, db.memoriesDao(), session, scope)
    val lettersSource = FakeLettersDataSource(me.id)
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
    val coupleSettings = CoupleSettings(couples, questions, calendar)
    val uploadQueue = FakeMemoryUploadQueue()
    val uploads = MemoryUploads(context, uploadQueue, couples, memories)
    val gamesSource = FakeGamesDataSource()
    val gamesRoom = FakeGamesRoomDataSource()
    val extrasSource = FakeExtrasDataSource()

    /** How often the answer queue asked for another try once online. */
    var gameRetries = 0
    val games = GamesRepository(gamesSource, db.gamesDao(), session, couples, clock) { gameRetries++ }
    val extras = ExtrasRepository(extrasSource, db.gamesDao(), session, games, clock)
    val gamePeople = GamePeopleSource(profiles, signedUrls, couples, clock)
    val foreground = FakeForeground()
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

    val songsSource = FakeSongsDataSource(me.id)
    val songs = SongsRepository(songsSource, db.songsDao(), session, preferences, clock, couples, scope)
    val roundsSource = FakeRoundsDataSource(me.id, TEST_PARTNER.id, clock)
    val rounds = RoundsRepository(roundsSource, storageSource, db.gamesDao(), session, games, songs, clock)
    val who = WhoRepository(roundsSource, db.gamesDao(), session, games, clock)
    val secretSongs = SecretSongs()
    val musicAccounts = FakeMusicAccountDataSource()
    val spotifyAccount =
        SpotifyAccountRepository(
            musicAccounts,
            songs,
            SpotifyApp("client", "flove-spotify://callback"),
            preferences,
            session,
            FakeDeviceSettings(),
            secretSongs,
            clock,
            scope,
        )
    val mediaSound = FakeMediaSound()
    val clipPlayer by lazy { ClipPlayer(spotify, playback, secretSongs, mediaSound, clock, scope) }
    val humQueue = FakeHumQueue()
    val humUploads = HumUploads(context, humQueue, roundsSource, storageSource, rounds, session, clock)
    val microphone = FakeMicrophone()
    val humSpeaker = FakeHumSpeaker()
    val humPlayer by lazy { HumPlayer(humSpeaker, signedUrls, scope) }
    val spotify = FakeSpotifyRemote(clock = clock)

    /** Made on the first use, so tests without music don't watch for it. */
    val playback by lazy {
        PlaybackController(
            spotify,
            SpotifyApp("client", "flove-spotify://callback"),
            preferences,
            songs,
            { true },
            secretSongs,
            foreground,
            clock,
            scope,
        )
    }
    val listenSource = FakeListenDataSource(me.id, clock)
    val listenRoom = FakeListenRoomDataSource()
    val listen by lazy {
        ListenTogether(listenSource, listenRoom, ServerClock(clock), session, couples, foreground, scope)
    }
    val inStep by lazy {
        InStep(
            listen,
            spotify,
            playback,
            ClipPlayer(spotify, playback, secretSongs, FakeMediaSound(), clock, scope),
            FakeMediaSound(),
            { false },
            ServerClock(clock),
            clock,
            foreground,
            scope,
        )
    }
    val gamesLive = GamesLive(gamesRoom, games, session, couples, foreground, scope)
    val feed =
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
    val streakSource = FakeStreakDataSource()
    val streak =
        com.hypergrapher.flove.core.data.StreakRepository(
            streakSource,
            session,
            couples,
            db.feedEventDao(),
            preferences,
            scope,
        )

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
