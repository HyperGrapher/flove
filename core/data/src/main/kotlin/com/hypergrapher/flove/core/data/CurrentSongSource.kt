package com.hypergrapher.flove.core.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.model.music.CurrentSong
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** What Spotify on this phone told Flove (docs/design/14-music.md 5.7). */
data class SpotifySignal(
    /** The Spotify app is on this phone. */
    val installed: Boolean = false,
    /** The song it named last; null until it says something, and for podcasts, adverts and own files. */
    val song: HeardSong? = null,
    /** It said something at all, so "Device Broadcast Status" is on. */
    val heard: Boolean = false,
    /** What the connected account plays while this phone is quiet (M21F). */
    val elsewhere: HeardSong? = null,
) {
    fun current(now: Instant): CurrentSong? {
        val here = song?.let { CurrentSong(it.ref, it.title, it.artist, it.playingAt(now)) }
        if (here?.playing == true) return here
        // Spotify's servers still name a song for a moment after it was paused here
        val there = elsewhere?.takeIf { it.playingAt(now) && it.ref != here?.ref } ?: return here
        // a phone that never said a word may well be the one that plays
        return CurrentSong(there.ref, there.title, there.artist, playing = true, elsewhere = heard)
    }
}

/** A song as the broadcast names it. [startedAt] is when it began, moved by a pause or a jump. */
data class HeardSong(
    val ref: SongRef,
    val title: String,
    val artist: String?,
    val lengthMs: Long,
    val startedAt: Instant,
    /** False once Spotify said that it stopped. */
    val going: Boolean = true,
) {
    /** A last word that is older than the song is long says nothing about now (Spotify was closed, for example). */
    fun playingAt(now: Instant): Boolean = going && now.isBefore(startedAt.plusMillis(lengthMs))
}

/**
 * The song Spotify plays on this phone. It is only listened for while somebody collects this, stays on the phone, and
 * is neither stored nor logged.
 */
interface CurrentSongSource {
    val signals: Flow<SpotifySignal>
}

/**
 * Spotify's own broadcast, which the person turns on in Spotify ("Device Broadcast Status"). Android 8 and later hand
 * it only to receivers registered in code. Any app could send it, so only an id of the right shape counts, and the
 * server looks the song up.
 */
@Singleton
class SpotifyBroadcast
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : CurrentSongSource {
        override val signals: Flow<SpotifySignal> =
            callbackFlow {
                var state = SpotifySignal(installed = installed())
                trySend(state)
                val receiver =
                    object : BroadcastReceiver() {
                        override fun onReceive(
                            context: Context,
                            intent: Intent,
                        ) {
                            state = state.after(intent)
                            trySend(state)
                        }
                    }
                val filter =
                    IntentFilter().apply {
                        addAction(METADATA)
                        addAction(PLAYBACK)
                    }
                ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
                awaitClose { context.unregisterReceiver(receiver) }
            }

        private fun installed(): Boolean =
            try {
                context.packageManager.getPackageInfo(SPOTIFY_PACKAGE, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
    }

internal const val METADATA = "com.spotify.music.metadatachanged"
internal const val PLAYBACK = "com.spotify.music.playbackstatechanged"
private const val SPOTIFY_PACKAGE = "com.spotify.music"
private const val TRACK_PREFIX = "spotify:track:"

/** The state after one broadcast. Both kinds carry the time they were sent, so a late one is judged by its own time. */
internal fun SpotifySignal.after(intent: Intent): SpotifySignal =
    when (intent.action) {
        METADATA -> {
            copy(installed = true, heard = true, song = heardSong(intent, going = song?.going ?: true))
        }

        PLAYBACK -> {
            val playing = intent.getBooleanExtra("playing", false)
            val position = intent.getIntExtra("playbackPosition", 0).coerceAtLeast(0)
            // Spotify's page lists the song's fields for the other broadcast only; when they are here they count
            val named = if (intent.hasExtra("id")) heardSong(intent, playing) else song
            copy(
                installed = true,
                heard = true,
                song = named?.copy(going = playing, startedAt = sentAt(intent).minusMillis(position.toLong())),
            )
        }

        else -> {
            this
        }
    }

private fun heardSong(
    intent: Intent,
    going: Boolean,
): HeardSong? {
    val id = intent.getStringExtra("id")?.takeIf { it.startsWith(TRACK_PREFIX) }?.removePrefix(TRACK_PREFIX)
    val title = intent.getStringExtra("track")?.trim()?.takeIf { it.isNotEmpty() }
    if (id == null || title == null) return null
    val ref = SongRef(SongService.Spotify, id).takeIf { it.valid } ?: return null
    return HeardSong(
        ref = ref,
        title = title,
        artist = intent.getStringExtra("artist")?.trim()?.takeIf { it.isNotEmpty() },
        lengthMs = intent.getIntExtra("length", 0).coerceAtLeast(0).toLong(),
        startedAt = sentAt(intent),
        going = going,
    )
}

private fun sentAt(intent: Intent): Instant = Instant.ofEpochMilli(intent.getLongExtra("timeSent", 0L))

/**
 * The best way that works (docs/design/14-music.md 5.7): Spotify's kit while it is connected, which is exact and needs
 * no setting, else Spotify's broadcast.
 */
@Singleton
class SpotifyCurrentSong
    @Inject
    constructor(
        private val remote: SpotifyRemote,
        private val broadcast: SpotifyBroadcast,
        private val secrets: SecretSongs,
    ) : CurrentSongSource {
        @OptIn(ExperimentalCoroutinesApi::class)
        override val signals: Flow<SpotifySignal> =
            remote.link
                .map { it is SpotifyLink.Connected }
                .distinctUntilChanged()
                .flatMapLatest { connected -> if (connected) remote.player.map { it.signal() } else broadcast.signals }
                // the song of a round is not named before the guess, although it plays
                .combine(secrets.refs) { signal, hidden ->
                    if (signal.song?.ref in hidden) signal.copy(song = null) else signal
                }
    }

internal fun SpotifyPlayer?.signal(): SpotifySignal {
    val ref = this?.ref ?: return SpotifySignal(installed = true, heard = true)
    return SpotifySignal(
        installed = true,
        heard = true,
        song = HeardSong(ref, title, artist, lengthMs, startedAt = at.minusMillis(positionMs), going = playing),
    )
}

/** This phone first; while it is quiet, what the connected account plays on any other device (M21F). */
@Singleton
class SongAnywhere
    @Inject
    constructor(
        phone: SpotifyCurrentSong,
        accounts: SpotifyAccountRepository,
        secrets: SecretSongs,
        clock: Clock,
    ) : CurrentSongSource {
        @OptIn(ExperimentalCoroutinesApi::class)
        override val signals: Flow<SpotifySignal> =
            phone.signals.flatMapLatest { here ->
                if (here.song?.playingAt(clock.now()) == true) {
                    flowOf(here)
                } else {
                    combine(accounts.myNow.onStart { emit(null) }, secrets.refs) { now, hidden ->
                        here.copy(elsewhere = now?.takeIf { it.song.ref !in hidden }?.heard())
                    }.distinctUntilChanged()
                }
            }
    }

private fun Listening.heard() =
    HeardSong(
        ref = song.ref,
        title = song.track.title,
        artist = song.track.artist,
        lengthMs = song.track.durationMs ?: 0,
        startedAt = at.minusMillis(positionMs),
        going = playing,
    )

@Module
@InstallIn(SingletonComponent::class)
abstract class CurrentSongModule {
    @Binds
    abstract fun currentSong(impl: SongAnywhere): CurrentSongSource
}
