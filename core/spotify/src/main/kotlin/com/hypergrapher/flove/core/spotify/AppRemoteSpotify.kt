package com.hypergrapher.flove.core.spotify

import android.content.Context
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.SpotifyApp
import com.hypergrapher.flove.core.data.SpotifyRemote
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import com.spotify.android.appremote.api.ConnectionParams
import com.spotify.android.appremote.api.Connector
import com.spotify.android.appremote.api.PlayerApi
import com.spotify.android.appremote.api.SpotifyAppRemote
import com.spotify.android.appremote.api.error.AuthenticationFailedException
import com.spotify.android.appremote.api.error.CouldNotFindSpotifyApp
import com.spotify.android.appremote.api.error.NotLoggedInException
import com.spotify.android.appremote.api.error.OfflineModeException
import com.spotify.android.appremote.api.error.UnsupportedFeatureVersionException
import com.spotify.android.appremote.api.error.UserNotAuthorizedException
import com.spotify.protocol.client.CallResult
import com.spotify.protocol.types.PlayerState
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** [SpotifyRemote] on Spotify's App Remote kit. The kit wants the main thread for connecting and answers there. */
@Singleton
class AppRemoteSpotify
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val app: SpotifyApp,
        private val clock: Clock,
    ) : SpotifyRemote {
        override val link = MutableStateFlow<SpotifyLink>(SpotifyLink.Off)
        override val player = MutableStateFlow<SpotifyPlayer?>(null)

        private var remote: SpotifyAppRemote? = null

        /** Grows with every connection and every hang-up, so a late answer of an old one is dropped. */
        private var attempt = 0

        override val installed: Boolean get() = SpotifyAppRemote.isSpotifyInstalled(context)

        override suspend fun connect(ask: Boolean): SpotifyProblem? =
            withContext(Dispatchers.Main.immediate) {
                if (!app.configured) return@withContext SpotifyProblem.NotAllowed
                hangUp()
                val mine = ++attempt
                link.value = SpotifyLink.Connecting
                val problem =
                    // the kit is not sure to answer: Spotify may be stopped by the phone, or its page left open
                    withTimeoutOrNull(if (ask) ASK_MS else QUIET_MS) { open(ask, mine) }
                        ?: Opened(null, SpotifyProblem.Failed)
                val connected = problem.remote
                if (mine != attempt) {
                    connected?.let(SpotifyAppRemote::disconnect)
                    return@withContext SpotifyProblem.Failed
                }
                if (connected == null) {
                    link.value = SpotifyLink.Off
                    return@withContext problem.problem
                }
                remote = connected
                val canPlay =
                    connected.userApi.capabilities
                        .answer()
                        ?.canPlayOnDemand == true
                if (mine == attempt) {
                    connected.playerApi.subscribeToPlayerState().setEventCallback { state ->
                        if (mine == attempt) player.value = state.toModel()
                    }
                    link.value = SpotifyLink.Connected(canPlay)
                }
                null
            }

        private class Opened(
            val remote: SpotifyAppRemote?,
            val problem: SpotifyProblem?,
        )

        private suspend fun open(
            ask: Boolean,
            mine: Int,
        ): Opened =
            suspendCancellableCoroutine { waiting ->
                val params =
                    ConnectionParams
                        .Builder(app.clientId)
                        .setRedirectUri(app.redirect)
                        .showAuthView(ask)
                        .build()
                SpotifyAppRemote.connect(
                    context,
                    params,
                    object : Connector.ConnectionListener {
                        override fun onConnected(connected: SpotifyAppRemote) {
                            if (waiting.isActive) {
                                waiting.resume(Opened(connected, null))
                            } else {
                                SpotifyAppRemote.disconnect(connected)
                            }
                        }

                        /** Also called later, when a connection that worked is lost. */
                        override fun onFailure(error: Throwable) {
                            if (waiting.isActive) {
                                waiting.resume(Opened(null, problemOf(error)))
                            } else if (mine == attempt) {
                                lost()
                            }
                        }
                    },
                )
            }

        private fun lost() {
            remote = null
            player.value = null
            link.value = SpotifyLink.Off
        }

        private fun hangUp() {
            remote?.let(SpotifyAppRemote::disconnect)
            lost()
        }

        override fun disconnect() {
            attempt++
            hangUp()
        }

        override suspend fun play(song: SongRef) =
            song.service == SongService.Spotify && tell { play("spotify:track:${song.id}") }

        override suspend fun resume() = tell { resume() }

        override suspend fun pause() = tell { pause() }

        override suspend fun seekTo(positionMs: Long) = tell { seekTo(positionMs) }

        override suspend fun next() = tell { skipNext() }

        override suspend fun previous() = tell { skipPrevious() }

        override suspend fun queue(song: SongRef) =
            song.service == SongService.Spotify && tell { queue("spotify:track:${song.id}") }

        private suspend fun tell(what: PlayerApi.() -> CallResult<*>): Boolean =
            withContext(Dispatchers.Main.immediate) {
                val connected = remote?.takeIf { it.isConnected } ?: return@withContext false
                connected.playerApi.what().answer() != null
            }

        /** Null when Spotify refused or said nothing for a while. */
        private suspend fun <T : Any> CallResult<T>.answer(): T? =
            withTimeoutOrNull(ANSWER_MS) {
                suspendCancellableCoroutine { waiting ->
                    setResultCallback { if (waiting.isActive) waiting.resume(it) }
                    setErrorCallback { if (waiting.isActive) waiting.resume(null) }
                }
            }

        private fun PlayerState.toModel(): SpotifyPlayer? = playerOf(this, clock.now())

        private companion object {
            const val ASK_MS = 180_000L
            const val QUIET_MS = 12_000L
            const val ANSWER_MS = 5_000L
        }
    }

private const val TRACK = "spotify:track:"

/** What the kit says as Flove keeps it; null when nothing is loaded. */
internal fun playerOf(
    state: PlayerState,
    at: java.time.Instant,
): SpotifyPlayer? {
    val track = state.track ?: return null
    val ref =
        track.uri
            ?.takeIf { it.startsWith(TRACK) && !track.isEpisode && !track.isPodcast }
            ?.let { SongRef(SongService.Spotify, it.removePrefix(TRACK)) }
            ?.takeIf { it.valid }
    val may = state.playbackRestrictions
    return SpotifyPlayer(
        ref = ref,
        title = track.name.orEmpty(),
        artist = track.artist?.name?.takeIf { it.isNotBlank() },
        lengthMs = track.duration.coerceAtLeast(0),
        positionMs = state.playbackPosition.coerceAtLeast(0),
        at = at,
        playing = !state.isPaused,
        canSkipNext = may?.canSkipNext != false,
        canSkipPrevious = may?.canSkipPrev != false,
        canSeek = may?.canSeek != false,
    )
}

internal fun problemOf(error: Throwable): SpotifyProblem =
    when (error) {
        is CouldNotFindSpotifyApp -> SpotifyProblem.NotInstalled
        is NotLoggedInException -> SpotifyProblem.SignedOut
        is OfflineModeException -> SpotifyProblem.Offline
        is UserNotAuthorizedException -> SpotifyProblem.SaidNo
        is AuthenticationFailedException -> SpotifyProblem.NotAllowed
        is UnsupportedFeatureVersionException -> SpotifyProblem.Update
        else -> SpotifyProblem.Failed
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class SpotifyModule {
    @Binds
    abstract fun remote(impl: AppRemoteSpotify): SpotifyRemote
}
