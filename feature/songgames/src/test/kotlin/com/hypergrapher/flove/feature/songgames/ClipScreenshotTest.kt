package com.hypergrapher.flove.feature.songgames

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.hypergrapher.flove.core.data.ClipPlayback
import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.PlayWay
import com.hypergrapher.flove.core.model.music.Playback
import com.hypergrapher.flove.core.model.music.RoundStatus
import com.hypergrapher.flove.core.model.music.RoundVerdict
import com.hypergrapher.flove.core.model.music.SongCard
import com.hypergrapher.flove.core.model.music.WhoAnswer
import com.hypergrapher.flove.core.model.music.WhoList
import com.hypergrapher.flove.core.model.music.WhoQuestion
import com.hypergrapher.flove.core.model.music.WhoRound
import com.hypergrapher.flove.core.model.music.playable
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongPlayer
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

private const val ME = "me"
private const val DENIZ = "deniz"

/** Guess the song and Who sent it? (M21E). */
class ClipScreenshotTest : SongGameScreenshots() {
    private val people = GamePeople(ME, DENIZ, "Alex", "Deniz")
    private val sunday = card("Second Sunday", "Northlight")
    private val round =
        GuessRound(
            id = "c1",
            kind = GuessRound.KIND_CLIP,
            sender = DENIZ,
            guesser = ME,
            status = RoundStatus.Sent,
            startMs = 72_000,
            clipMs = 10_000,
            hasHint = true,
            sentAt = Instant.parse("2026-12-24T18:00:00Z"),
        )
    private val asked =
        round.copy(
            status = RoundStatus.Guessed,
            extraUsed = 1,
            title = "Second Sunday",
            artist = "Northlight",
            card = sunday,
            guess = "sunday morning?",
        )
    private val right = asked.copy(status = RoundStatus.Done, verdict = RoundVerdict.Yes, guess = "second sunday")

    private fun card(
        title: String,
        artist: String,
    ) = SongCard("spotify", title.filter(Char::isLetter).padEnd(22, title[2]), title, artist)

    private fun GuessRound.mine() = copy(sender = ME, guesser = DENIZ)

    /** Spotify is connected and can start songs. */
    @Composable
    private fun WithSpotify(
        way: PlayWay = PlayWay.Here,
        content: @Composable () -> Unit,
    ) = CompositionLocalProvider(LocalSongPlayer provides SongPlayer(Playback(way = way)), content = content)

    private val home =
        HumUi(
            people,
            rounds = listOf(round, asked.mine().copy(id = "c2"), right.copy(id = "c3", title = "Blue Kitchen")),
        )

    @Test fun first_modern_en() = english("Clip_First") { ClipsContent(HumUi(people), SongGameRoutes()) }

    @Test fun rounds_small_de() = german("Clip_Rounds") { ClipsContent(home, SongGameRoutes()) }

    private val picked =
        ClipUi(
            people,
            sunday.playable(),
            songMs = 212_000,
            startMs = 72_000,
            hint = "we danced to it in socks",
            playback = ClipPlayback(ClipViewModel.DRAFT, progress = 0.4f),
            partnerCanPlay = true,
        )

    @Test fun pick_modern_en() = english("Clip_Pick") { ClipContent(picked, ClipActions()) }

    @Test fun pick_small_de() =
        german("Clip_Pick") {
            ClipContent(picked.copy(songMs = null, hint = "", playback = ClipPlayback()), ClipActions())
        }

    @Test fun free_modern_en() =
        english(
            "Clip_Free",
        ) { ClipContent(picked.copy(partnerCanPlay = false), ClipActions()) }

    @Test fun connect_small_de() =
        german(
            "Clip_Connect",
        ) { ClipContent(picked.copy(way = PlayWay.Connect), ClipActions()) }

    private val listening =
        GuessUi(people, round, guess = "sunday morning?", playback = HumPlayback("c1", progress = 0.6f))

    @Test fun listen_modern_en() = english("Clip_Listen") { WithSpotify { GuessContent(listening, GuessActions()) } }

    @Test fun listen_small_de() =
        german("Clip_Listen") {
            WithSpotify {
                val helped = round.copy(extraUsed = 1, hint = "we danced to it in socks", hintOpenedAt = round.sentAt)
                GuessContent(GuessUi(people, helped), GuessActions())
            }
        }

    @Test fun cantHear_small_de() =
        german("Clip_CantHear") {
            WithSpotify(PlayWay.InBrowser) { GuessContent(GuessUi(people, round), GuessActions()) }
        }

    @Test fun reveal_modern_en() = english("Clip_Reveal") { GuessContent(GuessUi(people, asked), GuessActions()) }

    @Test fun right_small_de() = german("Clip_Right") { GuessContent(GuessUi(people, right), GuessActions()) }

    @Test fun judge_modern_en() = english("Clip_Judge") { GuessContent(GuessUi(people, asked.mine()), GuessActions()) }

    private fun month(of: Int) = LocalDate.of(2026, of, 1)

    private val lanterns = card("Paper Lanterns", "Lale and the Harbour")
    private val months = listOf(month(6), month(9), month(11))
    private val who =
        WhoRound(
            "w1",
            DENIZ,
            round.sentAt,
            listOf(
                WhoQuestion("s1", DENIZ, null, card("Three Tides", "Kaya Lind"), month(9), months),
                WhoQuestion("s2", ME, "Our balcony in June.", lanterns, month(6), months),
                WhoQuestion("s3", DENIZ, null, card("Blue Kitchen", "Otis Varga"), month(11), months),
                WhoQuestion("s4", ME, null, card("Night Bus Home", "Northlight"), month(9), months),
                WhoQuestion("s5", DENIZ, null, card("Orange Season", "Kaya Lind"), month(6), months),
            ),
        )
    private val said = mapOf("s1" to DENIZ, "s2" to ME, "s3" to DENIZ, "s4" to ME, "s5" to ME)
    private val played =
        who.copy(
            answered = listOf(ME, DENIZ),
            answers =
                mapOf(
                    ME to said.mapValues { WhoAnswer(it.value, month(9)) },
                    DENIZ to said.mapValues { WhoAnswer(DENIZ, month(6)) } + ("s4" to WhoAnswer(ME, month(9))),
                ),
        )
    private val alone = played.copy(id = "w2", answered = listOf(ME), answers = played.answers - DENIZ)

    @Test fun who_modern_en() =
        english("Who_Home") {
            WhoContent(WhoUi(people, WhoList(14, 12, listOf(who, alone, played))), {}, SongGameRoutes())
        }

    @Test fun whoTooFew_small_de() =
        german(
            "Who_TooFew",
        ) { WhoContent(WhoUi(people, WhoList(8, 12)), {}, SongGameRoutes()) }

    private val question =
        WhoRoundUi(people, who, index = 1, answers = mapOf("s2" to WhoPick(DENIZ, month(9))), way = PlayWay.Here)

    @Test fun whoSound_modern_en() =
        english("Who_Sound") {
            WhoRoundContent(question.copy(playback = ClipPlayback("s2", progress = 0.3f)), WhoRoundActions())
        }

    @Test fun whoCovers_small_de() =
        german("Who_Covers") { WhoRoundContent(question.copy(way = PlayWay.InBrowser), WhoRoundActions()) }

    @Test fun whoResult_modern_en() =
        english(
            "Who_Result",
        ) { WhoRoundContent(WhoRoundUi(people, played), WhoRoundActions()) }

    @Test fun whoResult_small_de() =
        german(
            "Who_Result",
        ) { WhoRoundContent(WhoRoundUi(people, played), WhoRoundActions()) }

    @Test fun whoAlone_modern_en() =
        english(
            "Who_Alone",
        ) { WhoRoundContent(WhoRoundUi(people, alone), WhoRoundActions()) }
}
