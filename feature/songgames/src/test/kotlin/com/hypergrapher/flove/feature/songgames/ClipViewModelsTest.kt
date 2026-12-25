package com.hypergrapher.flove.feature.songgames

import android.content.Context
import androidx.compose.ui.draw.clip
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.RoundStage
import com.hypergrapher.flove.core.model.music.RoundStatus
import com.hypergrapher.flove.core.model.music.SongCard
import com.hypergrapher.flove.core.model.music.SongClip
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.WhoList
import com.hypergrapher.flove.core.model.music.WhoQuestion
import com.hypergrapher.flove.core.model.music.WhoRound
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.core.testing.TEST_ME
import com.hypergrapher.flove.core.testing.TEST_PARTNER
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

/** Picking seconds, guessing without a title, and "Who sent it?", on fakes and an in-memory Room (M21E). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class ClipViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val songId = "a".repeat(22)
    private val chosen =
        ChosenSong(SongPick.Ours("song1"), SongRef(SongService.Spotify, songId), "Second Sunday", "Northlight")

    private fun test(
        premium: Boolean = true,
        body: suspend TestScope.(FeatureEnv) -> Unit,
    ) = runTest(main.dispatcher, timeout = 30.seconds) {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.couples.refresh()
        env.profiles.refreshMe()
        env.spotify.canPlay = premium
        env.preferences.setSpotifyConnected(true)
        env.foreground.isForeground.value = true
        env.playback.connect()
        body(env)
    }

    private fun TestScope.watch(flow: Flow<*>) = backgroundScope.launch { flow.collect {} }

    private fun TestScope.picker(env: FeatureEnv): ClipViewModel =
        ClipViewModel(env.songs, env.rounds, env.clipPlayer, env.playback, env.gamePeople).also { watch(it.state) }

    private fun round(id: String) =
        GuessRound(
            id = id,
            kind = GuessRound.KIND_CLIP,
            sender = TEST_PARTNER.id,
            guesser = TEST_ME.id,
            status = RoundStatus.Sent,
            startMs = 72_000,
            clipMs = 10_000,
            title = "Second Sunday",
            card = SongCard("spotify", songId, "Second Sunday", "Northlight", spotifyId = songId),
            sentAt = Instant.parse("2026-12-20T18:00:00Z"),
        )

    @Test
    fun iPickTheSecondsListenAndSend() =
        test { env ->
            val vm = picker(env)
            vm.choose(chosen)
            vm.state.first { it.canSend }
            vm.moveTo(72_400)
            vm.setLength(20_000)
            vm.hint(" socks ")
            vm.state.first { it.startMs == 72_000L && it.lengthMs == 20_000L && it.hint.isNotEmpty() }
            vm.listen()
            env.spotify.player.first { it?.ref?.id == songId }
            val known = vm.state.first { it.songMs != null }
            assertEquals(
                "Spotify has said how long the song is",
                env.spotify.player.value
                    ?.lengthMs,
                known.songMs,
            )
            var sent = false
            vm.send { sent = true }
            vm.state.first { sent && !it.sending }
            val draft = env.roundsSource.clips.single()
            assertTrue(sent)
            assertEquals("socks", draft.hint)
            assertEquals(20_000, draft.lengthMs)
            env.spotify.player.first { it?.playing == false }
        }

    @Test
    fun withoutPremiumOnEitherSideHummingIsOffered() =
        test(premium = false) { env ->
            val mine = picker(env)
            mine.choose(chosen)
            assertEquals(ClipBlock.Me, mine.state.first { it.block != null }.block)
            env.spotify.canPlay = true
            env.playback.disconnect()
            env.preferences.setSpotifyConnected(true)
            env.playback.connect()
            env.roundsSource.partnerCanPlay = false
            val theirs = picker(env)
            theirs.choose(chosen)
            assertEquals(ClipBlock.Partner, theirs.state.first { it.block == ClipBlock.Partner }.block)
            assertFalse(theirs.state.value.canSend)
        }

    @Test
    fun nothingNamesTheSongBeforeTheGuess() =
        test { env ->
            env.roundsSource.rounds += round("c1")
            env.roundsSource.clip = SongClip(songId, 72_000, 10_000)
            val vm = GuessViewModel(env.rounds, env.humPlayer, env.clipPlayer, env.secretSongs, env.gamePeople)
            watch(vm.state)
            watch(env.playback.state)
            vm.start("c1")
            vm.state.first { it.round != null && it.people.myId.isNotEmpty() }
            vm.listen()
            env.spotify.player.first { it?.ref?.id == songId }
            val before = checkNotNull(vm.state.value.round)
            assertNull(before.title)
            assertNull(before.card)
            assertNull("the player is silent about it", env.playback.state.value.player)
            vm.more()
            assertEquals(
                15_000L,
                vm.state
                    .first { it.round?.extraUsed == 1 && it.busy == null }
                    .round
                    ?.clipLengthMs,
            )
            vm.type("second sunday")
            vm.guess()
            val after = vm.state.first { it.stage == RoundStage.Result && it.busy == null }
            assertEquals("Second Sunday", after.round?.card?.title)
            assertNotNull(
                env.playback.state
                    .first { it.player != null }
                    .player,
            )
        }

    private val june = LocalDate.of(2026, 6, 1)
    private val five =
        WhoRound(
            "w1",
            TEST_ME.id,
            Instant.parse("2026-12-20T18:00:00Z"),
            List(5) {
                val by = if (it % 2 == 0) TEST_ME.id else TEST_PARTNER.id
                WhoQuestion("s$it", by, null, SongCard("youtube", "video$it", "Song $it"), june, listOf(june))
            },
        )

    @Test
    fun fiveQuestionsAndThenHowIDid() =
        test { env ->
            env.roundsSource.drawn = five
            val start = WhoViewModel(env.who, env.gamePeople)
            watch(start.state)
            var opened: String? = null
            start.play { opened = it }
            start.state.first { opened != null && !it.starting }
            assertEquals("w1", opened)
            val vm = WhoRoundViewModel(env.who, env.clipPlayer, env.playback, env.gamePeople)
            watch(vm.state)
            vm.start("w1")
            vm.state.first { it.asking }
            vm.next()
            assertEquals("no answer, no next song", 0, vm.state.value.index)
            repeat(5) { i ->
                vm.pick { it.copy(who = TEST_ME.id) }
                vm.pick { it.copy(month = june) }
                vm.state.first { it.index == i && it.pick.answer != null }
                vm.next()
            }
            val done = vm.state.first { it.justPlayed && !it.asking }
            assertEquals(3, done.round?.people(TEST_ME.id))
            assertEquals(5, done.round?.months(TEST_ME.id))
        }

    @Test
    fun offlineTheAnswersStay() =
        test { env ->
            env.roundsSource.who = WhoList(14, 12, listOf(five.copy(questions = five.questions.take(1))))
            val vm = WhoRoundViewModel(env.who, env.clipPlayer, env.playback, env.gamePeople)
            watch(vm.state)
            vm.start("w1")
            vm.state.first { it.asking }
            vm.pick { WhoPick(TEST_ME.id, june) }
            vm.state.first { it.pick.answer != null }
            env.roundsSource.error = IOException("offline")
            vm.next()
            val still = vm.state.first { it.notice == WhoNotice.Offline }
            assertNotNull(still.pick.answer)
            assertTrue(still.asking)
        }
}
