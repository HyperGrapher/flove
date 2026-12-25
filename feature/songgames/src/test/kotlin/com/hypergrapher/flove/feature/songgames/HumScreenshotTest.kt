package com.hypergrapher.flove.feature.songgames

import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.data.HumRecording
import com.hypergrapher.flove.core.data.PendingHum
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.HumDraft
import com.hypergrapher.flove.core.model.music.HumProblem
import com.hypergrapher.flove.core.model.music.HumWeek
import com.hypergrapher.flove.core.model.music.RoundStatus
import com.hypergrapher.flove.core.model.music.RoundVerdict
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate

private const val ME = "me"
private const val DENIZ = "deniz"

class HumScreenshotTest : SongGameScreenshots() {
    private val people = GamePeople(ME, DENIZ, "Alex", "Deniz")
    private val peaks =
        listOf(
            18,
            46,
            52,
            30,
            14,
            22,
            48,
            66,
            58,
            20,
            74,
            100,
            92,
            44,
            40,
            62,
            50,
            26,
            16,
            34,
            40,
            58,
            64,
            36,
            54,
            88,
            96,
            60,
            22,
            44,
            46,
            28,
            18,
            38,
        )
    private val week = HumWeek(used = 0, limit = 3, nextMonday = LocalDate.of(2026, 12, 28))

    private val toGuess =
        GuessRound(
            id = "r1",
            sender = DENIZ,
            guesser = ME,
            status = RoundStatus.Sent,
            path = "c/hums/r1.m4a",
            durationMs = 9_100,
            peaks = peaks,
            hasHint = true,
            sentAt = Instant.parse("2026-12-24T18:00:00Z"),
        )
    private val asked =
        toGuess.copy(
            status = RoundStatus.Guessed,
            hint = "we danced to it in socks",
            hintOpenedAt = toGuess.sentAt,
            title = "Second Sunday",
            artist = "Northlight",
            guess = "sunday morning?",
        )
    private val right = asked.copy(status = RoundStatus.Done, verdict = RoundVerdict.Yes, guess = "Second Sunday")
    private val gaveUp = asked.copy(id = "r3", status = RoundStatus.Done, gaveUp = true, guess = null, saved = true)

    /** The same round from the other side. */
    private fun GuessRound.mine() = copy(sender = ME, guesser = DENIZ)

    private val waits = asked.mine().copy(status = RoundStatus.Sent, guess = null, hintOpenedAt = null)
    private val draft = HumDraft("d1", "Paper Lanterns", null, null, 8_000, peaks)

    private val home =
        HumUi(
            people,
            week.copy(used = 1),
            listOf(toGuess, right.copy(id = "r2"), waits.copy(id = "r4", title = "Blue Umbrella")),
            listOf(PendingHum(draft, HumProblem.Failed)),
        )

    @Test fun first_modern_en() = english("Hum_First") { HumContent(HumUi(people, week), HumActions()) }

    @Test fun rounds_modern_en() = english("Hum_Rounds") { HumContent(home, HumActions()) }

    @Test fun rounds_small_de() =
        german(
            "Hum_Rounds",
        ) { HumContent(home.copy(week = week.copy(used = 3)), HumActions()) }

    private val fresh = HumRecordUi(people, week = week)
    private val running =
        fresh.copy(recording = HumRecording.Running(6_200, List(62) { peaks[it / 2] }))
    private val done = HumRecording.Done(File("hum.m4a"), 9_100, peaks)
    private val named =
        fresh.copy(recording = done, words = HumWords("Second Sunday", "Northlight", "we danced to it in socks"))

    @Test fun ready_modern_en() =
        english("Record_Ready") { HumRecordContent(fresh, granted = false, denied = false, HumRecordActions()) }

    @Test fun running_modern_en() =
        english("Record_Running") { HumRecordContent(running, granted = true, denied = false, HumRecordActions()) }

    @Test fun denied_small_de() =
        german("Record_Denied") { HumRecordContent(fresh, granted = false, denied = true, HumRecordActions()) }

    @Test fun named_modern_en() =
        english("Record_Named") { HumRecordContent(named, granted = true, denied = false, HumRecordActions()) }

    @Test fun named_small_de() =
        german("Record_Named") { HumRecordContent(named, granted = true, denied = false, HumRecordActions()) }

    private val guessing =
        GuessUi(
            people,
            toGuess.copy(hint = asked.hint),
            guess = "sunday morning?",
            playback = HumPlayback("r1", progress = 0.4f),
        )

    @Test fun guess_modern_en() = english("Guess_Listen") { GuessContent(guessing, GuessActions()) }

    @Test fun guess_small_de() = german("Guess_Listen") { GuessContent(GuessUi(people, toGuess), GuessActions()) }

    @Test fun asked_modern_en() = english("Guess_Asked") { GuessContent(GuessUi(people, asked), GuessActions()) }

    @Test fun right_modern_en() = english("Guess_Right") { GuessContent(GuessUi(people, right), GuessActions()) }

    @Test fun right_small_de() = german("Guess_Right") { GuessContent(GuessUi(people, right.mine()), GuessActions()) }

    @Test fun gaveUp_modern_en() =
        english("Guess_NoIdea") { GuessContent(GuessUi(people, gaveUp.copy(path = null)), GuessActions()) }

    @Test fun wait_small_de() = german("Guess_Wait") { GuessContent(GuessUi(people, waits), GuessActions()) }

    @Test fun judge_modern_en() = english("Guess_Judge") { GuessContent(GuessUi(people, asked.mine()), GuessActions()) }

    @Test fun judge_small_de() = german("Guess_Judge") { GuessContent(GuessUi(people, asked.mine()), GuessActions()) }
}
