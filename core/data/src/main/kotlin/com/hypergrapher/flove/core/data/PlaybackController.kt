package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.PlayableSong
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.PlaybackRules
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** What came of a tap on Play. */
sealed interface PlayResult {
    data object Started : PlayResult

    /** The song has to be opened in its own app or in the browser. */
    data object OpenIt : PlayResult

    /** Spotify has a song that may be this one: my answer comes first. */
    data class AskSame(
        val song: PlayableSong,
    ) : PlayResult

    /** "Connect Spotify" comes first. */
    data object ConnectFirst : PlayResult

    data class Failed(
        val problem: SpotifyProblem,
    ) : PlayResult
}

/**
 * The one remote of the app (docs/design/14-music.md 5.6): what Spotify plays, what Flove started and what comes next.
 * Connected only while Flove is in front; Spotify plays on by itself. Flove never makes a sound.
 */
@Singleton
@Suppress("TooManyFunctions") // one per button of a player
class PlaybackController
    @Inject
    constructor(
        private val remote: SpotifyRemote,
        private val app: SpotifyApp,
        private val preferences: UserPreferences,
        private val songs: SongsRepository,
        private val quiet: QuietPhone,
        private val secrets: SecretSongs,
        foreground: ForegroundState,
        private val clock: Clock,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        /** What Flove started: the songs in their order, which one plays, and how many Spotify's queue has got. */
        private data class Started(
            val list: List<PlayableSong>,
            val index: Int = 0,
            val queued: Int = 0,
            /** Spotify has shown this song; before that it may still name the one from before. */
            val seen: Boolean = false,
            val at: Instant,
        ) {
            val song: PlayableSong get() = list[index]
        }

        private data class Mine(
            val started: Started? = null,
            val barClosed: Boolean = false,
            val problem: SpotifyProblem? = null,
        )

        private val mine = MutableStateFlow(Mine())
        private val connecting = Mutex()
        private val queueing = Mutex()

        /** Spotify's own page is open, so Flove being behind it is no reason to hang up. */
        @Volatile private var asking = false

        val state: StateFlow<Playback> =
            combine(
                preferences.spotifyConnected,
                remote.link,
                remote.player,
                mine,
                secrets.refs,
            ) { wanted, link, player, my, hidden ->
                playback(wanted, link, player?.takeIf { it.ref !in hidden }, my)
            }.stateIn(scope, SharingStarted.Eagerly, playback(false, SpotifyLink.Off, null, Mine()))

        init {
            scope.launch {
                combine(foreground.isForeground, preferences.spotifyConnected, ::Pair)
                    .distinctUntilChanged()
                    .collect { (front, wanted) ->
                        if (front && wanted) {
                            scope.launch { reach(ask = false) }
                        } else if (!asking) {
                            remote.disconnect()
                        }
                    }
            }
            scope.launch { remote.player.collect { if (it != null) follow(it) } }
        }

        private fun playback(
            wanted: Boolean,
            link: SpotifyLink,
            player: SpotifyPlayer?,
            my: Mine,
        ): Playback {
            val installed = remote.installed
            return Playback(
                way =
                    when {
                        !installed -> PlayWay.InBrowser
                        !app.configured -> PlayWay.InSpotify
                        !wanted -> PlayWay.Connect
                        link == SpotifyLink.Connected(canPlay = false) -> PlayWay.InSpotify
                        else -> PlayWay.Here
                    },
                installed = installed,
                configured = app.configured,
                wanted = wanted,
                link = link,
                player = player,
                song = my.started?.song,
                next = my.started?.let { it.list.getOrNull(it.index + 1) },
                barClosed = my.barClosed,
                problem = my.problem,
            )
        }

        /** The switch "Connect Spotify" on: Spotify asks the person once. Null when it worked. */
        suspend fun connect(): SpotifyProblem? {
            asking = true
            return try {
                reach(ask = true)
            } finally {
                asking = false
            }
        }

        /** The switch off: Flove forgets it here, and my partner's app no longer counts on it. */
        suspend fun disconnect() {
            preferences.setSpotifyConnected(false)
            mine.value = Mine()
            remote.disconnect()
            songs.setMusicAbility(null)
        }

        /** One attempt at a time. A yes that was taken back in Spotify turns the switch off. */
        private suspend fun reach(ask: Boolean): SpotifyProblem? =
            connecting.withLock {
                val already = remote.link.value is SpotifyLink.Connected
                val problem =
                    when {
                        !remote.installed -> SpotifyProblem.NotInstalled
                        already -> null
                        else -> remote.connect(ask)
                    }
                mine.update { it.copy(problem = problem) }
                val link = remote.link.value
                when {
                    problem == null && link is SpotifyLink.Connected -> {
                        if (ask) preferences.setSpotifyConnected(true)
                        if (!already) scope.launch { songs.setMusicAbility(link.canPlay) }
                    }

                    problem == SpotifyProblem.SaidNo && !ask -> {
                        preferences.setSpotifyConnected(false)
                    }
                }
                problem
            }

        suspend fun play(song: PlayableSong): PlayResult {
            // only where it matters: this phone could start it in Spotify
            val ready = if (waitedWay() in SPOTIFY_WAYS) songs.withSpotify(song) else song
            val unsure = ready.spotifyRef == null && ready.track?.spotify != null
            return if (unsure) PlayResult.AskSame(ready) else start(listOf(ready))
        }

        /** "Listen too": my partner's song from the place where it is for them right now (M21F). */
        suspend fun join(listening: Listening): PlayResult {
            val song = PlayableSong(listening.song.ref, track = listening.song.track)
            val result = start(listOf(song))
            if (result != PlayResult.Started) return result
            // a jump before Spotify has the song would move the old one
            val on =
                withTimeoutOrNull(START_PATIENCE.toMillis()) {
                    remote.player.first { it != null && PlaybackRules.same(song, it) }
                }
            if (on != null && listening.shows(clock.now())) remote.seekTo(listening.positionAt(clock.now()))
            return result
        }

        /** "Is this the same song?": yes plays Spotify's, no opens the one of YouTube Music from now on. */
        suspend fun answerSame(
            song: PlayableSong,
            same: Boolean,
        ): PlayResult {
            songs.setSame(song, same)
            val version = song.track?.spotify
            if (!same || version == null) return PlayResult.OpenIt
            return start(listOf(song.copy(track = song.track?.copy(spotify = version.copy(sure = true)))))
        }

        /**
         * A memory or a letter with its song opened: Spotify starts it by itself, if the person wants that and nothing
         * else is to be heard (docs/design/14-music.md 5.5). True when it started.
         */
        suspend fun startWithMoment(song: PlayableSong): Boolean {
            if (!preferences.songsWithMoments.first() || !quiet.allowsSound()) return false
            if (waitedWay() != PlayWay.Here || reach(ask = false) != null) return false
            val before = withTimeoutOrNull(PLAYER_WAIT_MS) { remote.player.filterNotNull().first() }
            val ready = if (before?.playing == true) null else songs.withSpotify(song).takeIf { it.spotifyRef != null }
            val canPlay = remote.link.value == SpotifyLink.Connected(canPlay = true)
            return ready != null && canPlay && start(listOf(ready)) == PlayResult.Started
        }

        /** The page is closed: its song pauses, unless something else plays by now. */
        suspend fun endWithMoment(song: PlayableSong) {
            val playing = remote.player.value?.playing == true
            if (playing && mine.value.started
                    ?.song
                    ?.ref == song.ref
            ) {
                remote.pause()
            }
        }

        /** The [list] one after the other; the songs Spotify doesn't have are left out. */
        suspend fun playAll(list: List<PlayableSong>): PlayResult = start(list.filter { it.spotifyRef != null })

        private suspend fun start(list: List<PlayableSong>): PlayResult {
            if (list.firstOrNull()?.spotifyRef == null) return PlayResult.OpenIt
            return whyNot() ?: begin(list)
        }

        /** Connects if it has to. Null when Spotify can start a song from here now. */
        internal suspend fun whyNot(): PlayResult? =
            when (waitedWay()) {
                PlayWay.Connect -> {
                    PlayResult.ConnectFirst
                }

                PlayWay.Here -> {
                    val problem = reach(ask = false)
                    when {
                        problem != null -> PlayResult.Failed(problem)

                        // only now it turned out that this account can't
                        remote.link.value == SpotifyLink.Connected(canPlay = false) -> PlayResult.OpenIt

                        else -> null
                    }
                }

                else -> {
                    PlayResult.OpenIt
                }
            }

        /** A clip plays next: what Flove started before is over, and the mini player goes. */
        internal fun letGo() {
            mine.value = Mine()
        }

        /** The stored switch is read once more: right after the start of the app the state may not know it yet. */
        private suspend fun waitedWay(): PlayWay =
            playback(preferences.spotifyConnected.first(), remote.link.value, remote.player.value, mine.value).way

        private suspend fun begin(list: List<PlayableSong>): PlayResult {
            val before = mine.value
            mine.value = Mine(Started(list, at = clock.now()))
            if (!remote.play(checkNotNull(list.first().spotifyRef))) {
                mine.value = before.copy(problem = SpotifyProblem.Failed)
                return PlayResult.Failed(SpotifyProblem.Failed)
            }
            fillQueue()
            return PlayResult.Started
        }

        /** Spotify's queue holds the next five; more follow while Flove is open. */
        private suspend fun fillQueue() =
            queueing.withLock {
                while (true) {
                    val now = mine.value.started ?: return@withLock
                    val next = now.queued + 1
                    if (next > now.list.lastIndex || next > now.index + PlaybackRules.AHEAD) return@withLock
                    remote.queue(checkNotNull(now.list[next].spotifyRef))
                    mine.update { my ->
                        if (my.started?.list === now.list) my.copy(started = my.started.copy(queued = next)) else my
                    }
                }
            }

        /** Spotify said what it plays: the song Flove started, a later one of its list, or something else. */
        private suspend fun follow(player: SpotifyPlayer) {
            val now = mine.value.started ?: return
            val found = (now.index..now.list.lastIndex).firstOrNull { PlaybackRules.same(now.list[it], player) }
            when {
                found != null -> {
                    mine.update { my ->
                        if (my.started?.list ===
                            now.list
                        ) {
                            my.copy(started = my.started.copy(index = found, seen = true))
                        } else {
                            my
                        }
                    }
                    if (found != now.index) fillQueue()
                }

                // the old song, for a moment after the start
                !now.seen && Duration.between(now.at, clock.now()) < START_PATIENCE -> {
                    Unit
                }

                // somebody chose another song in Spotify itself
                else -> {
                    mine.update { if (it.started?.list === now.list) it.copy(started = null) else it }
                }
            }
        }

        /** Play or pause, whatever Spotify has on. */
        suspend fun toggle(): Boolean = if (remote.player.value?.playing == true) remote.pause() else remote.resume()

        suspend fun pause(): Boolean = remote.pause()

        suspend fun seekTo(positionMs: Long): Boolean = remote.seekTo(positionMs)

        suspend fun next(): Boolean = remote.next()

        suspend fun previous(): Boolean = remote.previous()

        /** Hides the mini player until Flove starts another song. The music goes on. */
        fun closeBar() = mine.update { it.copy(barClosed = true) }

        fun clearProblem() = mine.update { it.copy(problem = null) }

        private companion object {
            val SPOTIFY_WAYS = setOf(PlayWay.Here, PlayWay.Connect)

            /** Right after connecting Spotify says within a moment what it has on, or nothing at all. */
            const val PLAYER_WAIT_MS = 1_500L
            val START_PATIENCE: Duration = Duration.ofSeconds(8)
        }
    }
