package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.datastore.PendingSong
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.music.CurrentSong
import com.hypergrapher.flove.core.model.music.MomentSong
import com.hypergrapher.flove.core.model.music.MomentSource
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongReaction
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongSearchState
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyVersion
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.network.SongDraft
import com.hypergrapher.flove.core.testing.FixedClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Duration

private val LANTERNS = SongRef(SongService.Spotify, "A".repeat(22))
private val HARBOUR = SongRef(SongService.YouTube, "abc_DEF-123")

/** M21A: our songs and the Songs of the moment as Room holds them (docs/design/14-music.md 4). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SongsRepositoryTest {
    private fun songs(block: suspend DataTestEnv.() -> Unit) =
        runTest(UnconfinedTestDispatcher()) { DataTestEnv(backgroundScope).block() }

    private fun secondsAgo(count: Int) = FixedClock.instant.minusSeconds(count.toLong())

    @Test
    fun `a shared song is on the phone with its track, day, line and reactions`() =
        songs {
            songsSource.tracks[LANTERNS] = Track("Paper Lanterns", "Lale", "https://x.test/c.jpg", 640, 640, 200_000)
            val id = (songs.share(SongDraft(LANTERNS, note = "Ours"), today = true) as Outcome.Success).value
            songs.react(id, SongReaction.Fire)

            val song = songs.songs.first().single()
            assertEquals("Paper Lanterns" to "Lale", song.title to song.artist)
            assertEquals("Ours", song.note)
            assertEquals(songsSource.today, song.day)
            assertEquals(mapOf(ME.id to SongReaction.Fire), song.reactions)
            assertEquals(songsSource.tracks[LANTERNS], song.track)
        }

    @Test
    fun `a removed song is gone, and own words win over the service's`() =
        songs {
            songsSource.tracks[LANTERNS] = Track("Paper Lanterns", "Lale")
            val id = (songs.share(SongDraft(LANTERNS), today = false) as Outcome.Success).value
            songs.edit(id, "The one from the boat", null, null)
            val named = songs.songs.first().single()
            assertEquals("The one from the boat" to "Lale", named.title to named.artist)
            songs.delete(id)
            assertTrue(songs.songs.first().isEmpty())
        }

    @Test
    fun `every page of a long list is fetched`() =
        songs {
            repeat(450) {
                songsSource.songs +=
                    Song("s$it", ME.id, HARBOUR, ownTitle = "n", createdAt = secondsAgo(it))
            }
            songs.refresh()
            assertEquals(450, songs.songs.first().size)
            assertTrue(songs.feedInfo.first().complete)
        }

    @Test
    fun `the playing song goes up with the service's name, or the phone's when nobody else knows it`() =
        songs {
            val playing = CurrentSong(LANTERNS, "Paper Lanterns", "Lale", playing = true)
            songs.addCurrent(playing)
            songsSource.moments.getValue(ME.id).let {
                assertEquals("Paper Lanterns" to "Lale", it.ownTitle to it.ownArtist)
                assertEquals(MomentSource.SpotifyNow, it.source)
            }
            songsSource.tracks[LANTERNS] = Track("Paper Lanterns", "Lale")
            songs.addCurrent(playing)
            assertNull(songsSource.moments.getValue(ME.id).ownTitle)
            assertEquals(listOf(LANTERNS.url, LANTERNS.url), songsSource.resolved)
        }

    @Test
    fun `undo puts the earlier song back with its time, or takes the first one off`() =
        songs {
            val earlier =
                MomentSong(ME.id, HARBOUR, "Harbour", note = "Rain", setAt = FixedClock.instant.minusSeconds(7_200))
            songsSource.moments[ME.id] = earlier
            songs.setMoment(SongDraft(LANTERNS, "Paper Lanterns"), MomentSource.Picked)
            songs.restoreMoment(earlier)
            assertEquals(earlier, songs.moments.first().single())
            songs.restoreMoment(null)
            assertTrue(songs.moments.first().isEmpty())
        }

    @Test
    fun `a kept moment is in our songs under the partner's name, once`() =
        songs {
            songsSource.moments[PARTNER.id] = MomentSong(PARTNER.id, HARBOUR, "Harbour", setAt = FixedClock.instant)
            repeat(2) { songs.keepMoment(PARTNER.id) }
            assertEquals(
                PARTNER.id,
                songs.songs
                    .first()
                    .single()
                    .sharedBy,
            )
            assertTrue(
                songs.moments
                    .first()
                    .single()
                    .kept,
            )
        }

    @Test
    fun `a known young track is not looked up again when somebody opens the song`() =
        songs {
            val old = Track("Paper Lanterns", fetchedAt = clock.now().minus(Duration.ofDays(31)))
            val song = Song("s1", ME.id, LANTERNS, createdAt = clock.now(), track = old)
            songs.freshen(song.copy(track = old.copy(fetchedAt = clock.now().minus(Duration.ofDays(29)))))
            assertTrue(songsSource.resolved.isEmpty())
            songs.freshen(song)
            assertEquals(1, songsSource.resolved.size)
        }

    @Test
    fun `without a connection the songs stay`() =
        songs {
            songs.share(SongDraft(HARBOUR, "Harbour"), today = true)
            songsSource.error = IOException("offline")
            assertEquals(Outcome.Failure(FloveError.Network), songs.share(SongDraft(LANTERNS, "x"), today = true))
            songs.refresh()
            assertEquals(
                "Harbour",
                songs.songs
                    .first()
                    .single()
                    .title,
            )
        }

    @Test
    fun `a feed row knows its song, and goes when the song is removed`() =
        songs {
            coupleSource.snapshot = COUPLE
            couples.refresh()
            songsSource.songs += Song("s1", PARTNER.id, HARBOUR, ownTitle = "Harbour", createdAt = clock.now())
            feedSource.events +=
                FeedEvent(
                    id = "e1",
                    coupleId = "couple1",
                    actorId = PARTNER.id,
                    type = "song_shared",
                    subjectType = "song",
                    subjectId = "s1",
                    day = songsSource.today,
                    payloadJson = "{}",
                    silent = false,
                    createdAt = clock.now(),
                )
            songs.refresh()
            feed.refreshLatest("couple1")
            val row = feed.feed.first { it?.items?.isNotEmpty() == true }
            assertEquals(
                "Harbour",
                row!!
                    .items
                    .single()
                    .song
                    ?.title,
            )
            songsSource.songs.clear()
            songs.refresh()
            assertTrue(
                feed.feed
                    .first { it?.items?.isEmpty() == true }!!
                    .items
                    .isEmpty(),
            )
        }

    @Test
    fun `a song shared while signed out is still there after signing in`() =
        songs {
            preferences.setCacheOwner("somebody else")
            songs.setPending(PendingSong(HARBOUR.url, "Harbour"))
            auth.state.value = SessionState.SignedOut
            assertEquals(PendingSong(HARBOUR.url, "Harbour"), songs.pending.first())
            assertFalse(songs.loaded.value)
        }

    @Test
    fun `a song in my closed letter is mine to play, and in no list`() =
        songs {
            songsSource.songs +=
                Song("s1", ME.id, LANTERNS, ownTitle = "For the night", createdAt = secondsAgo(1), letterId = "l1")
            songs.refresh()
            assertTrue(songs.songs.first().isEmpty())
            assertEquals(
                "l1",
                songs.allSongs
                    .first()
                    .single()
                    .letterId,
            )
            assertTrue(
                songs.feedInfo
                    .first()
                    .songs
                    .isEmpty(),
            )
        }

    @Test
    fun `sharing a video looks for its Spotify version, and my answer changes what the phone has`() =
        songs {
            songsSource.tracks[HARBOUR] = Track("Harbour", "Mira")
            songsSource.versions[HARBOUR.id] =
                SpotifyVersion(LANTERNS.id, sure = false, title = "Harbour (Live)", artist = "Mira")
            songs.share(SongDraft(HARBOUR), today = false)
            val song = songs.songs.first { it.single().track?.matchedAt != null }.single()
            assertEquals(listOf(HARBOUR.id), songsSource.matched)
            assertEquals("Harbour (Live)", song.track?.spotify?.title)
            assertNull(song.spotifyRef)
            songs.setSame(song.playable(), true)
            assertEquals(
                LANTERNS,
                songs.songs
                    .first()
                    .single()
                    .spotifyRef,
            )
            songs.setSame(song.playable(), false)
            assertNull(
                songs.songs
                    .first()
                    .single()
                    .track
                    ?.spotify,
            )
            songs.withSpotify(
                songs.songs
                    .first()
                    .single()
                    .playable(),
            )
            assertEquals("asked once in 30 days", 1, songsSource.matched.size)
        }

    @Test
    fun `a search that fails is one that can be tried again`() =
        songs {
            songsSource.error = IllegalStateException("offline")
            assertEquals(SongSearchState.Unavailable, songs.search("ferry", SongService.Spotify).state)
        }
}
