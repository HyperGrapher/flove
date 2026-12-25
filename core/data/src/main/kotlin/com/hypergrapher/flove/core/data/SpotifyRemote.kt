package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SpotifyLink
import com.hypergrapher.flove.core.model.music.SpotifyPlayer
import com.hypergrapher.flove.core.model.music.SpotifyProblem
import kotlinx.coroutines.flow.StateFlow

/** This build at Spotify: its client id (empty when the secret is missing) and the address Spotify answers to. */
data class SpotifyApp(
    val clientId: String,
    val redirect: String,
) {
    val configured: Boolean get() = clientId.isNotBlank()
}

/**
 * The Spotify app on this phone, steered through Spotify's own kit (docs/design/14-music.md 5.6). `core:spotify` has
 * the only code that touches the kit. The calls that steer answer false when Spotify did not take them.
 */
interface SpotifyRemote {
    val installed: Boolean
    val link: StateFlow<SpotifyLink>

    /** Null while not connected. */
    val player: StateFlow<SpotifyPlayer?>

    /** Connects; only with [ask] may Spotify show its page where the person says yes. Null when it worked. */
    suspend fun connect(ask: Boolean): SpotifyProblem?

    fun disconnect()

    suspend fun play(song: SongRef): Boolean

    suspend fun resume(): Boolean

    suspend fun pause(): Boolean

    suspend fun seekTo(positionMs: Long): Boolean

    suspend fun next(): Boolean

    suspend fun previous(): Boolean

    suspend fun queue(song: SongRef): Boolean
}
