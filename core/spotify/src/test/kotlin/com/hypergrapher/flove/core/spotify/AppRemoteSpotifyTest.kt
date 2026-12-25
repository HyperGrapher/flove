package com.hypergrapher.flove.core.spotify

import com.hypergrapher.flove.core.model.music.SpotifyProblem
import com.hypergrapher.flove.core.testing.FixedClock
import com.spotify.android.appremote.api.error.CouldNotFindSpotifyApp
import com.spotify.android.appremote.api.error.UserNotAuthorizedException
import com.spotify.protocol.mappers.gson.GsonMapper
import com.spotify.protocol.types.PlayerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** What Spotify sends, read by the kit itself, as Flove understands it. */
class AppRemoteSpotifyTest {
    private fun state(
        uri: String,
        podcast: Boolean = false,
    ): PlayerState {
        val json =
            """{"track":{"uri":"$uri","name":"Slow Ferry","artist":{"name":"Mira Sol","uri":"spotify:artist:1"},
            "duration_ms":221000,"is_episode":$podcast,"is_podcast":$podcast},"is_paused":false,"playback_speed":1.0,
            "playback_position":84000,
            "playback_restrictions":{"can_skip_next":false,"can_skip_prev":true,"can_seek":true}}"""
        return GsonMapper
            .create()
            .toJsonArray("[$json]")
            .getObjectAt(0)
            .getAs(PlayerState::class.java)
    }

    @Test
    fun aSongWithItsPlaceAndWhatIsAllowed() {
        val player = checkNotNull(playerOf(state("spotify:track:4cOdK2wGLETKBW3PvgPWqT"), FixedClock.instant))
        assertEquals("4cOdK2wGLETKBW3PvgPWqT", player.ref?.id)
        assertEquals("Slow Ferry" to "Mira Sol", player.title to player.artist)
        assertEquals(221_000L, player.lengthMs)
        assertEquals(85_000L, player.positionAt(FixedClock.instant.plusSeconds(1)))
        assertFalse(player.canSkipNext)
    }

    @Test
    fun aPodcastAndAFileOfThePhoneAreNoSongs() {
        assertNull(playerOf(state("spotify:episode:4cOdK2wGLETKBW3PvgPWqT", podcast = true), FixedClock.instant)?.ref)
        assertNull(playerOf(state("spotify:local:a:b:c:200"), FixedClock.instant)?.ref)
    }

    @Test
    fun everyRefusalHasItsOwnSentence() {
        assertEquals(SpotifyProblem.NotInstalled, problemOf(CouldNotFindSpotifyApp()))
        assertEquals(SpotifyProblem.SaidNo, problemOf(UserNotAuthorizedException("no", null)))
        assertEquals(SpotifyProblem.Failed, problemOf(IllegalStateException()))
    }
}
