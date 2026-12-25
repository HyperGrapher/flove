package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.DevTune
import com.hypergrapher.flove.core.data.HumMicrophone
import com.hypergrapher.flove.core.data.HumQueue
import com.hypergrapher.flove.core.data.HumSpeaker
import com.hypergrapher.flove.core.data.MediaSound
import com.hypergrapher.flove.core.model.music.ClipDraft
import com.hypergrapher.flove.core.model.music.ClipRules
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.HumDraft
import com.hypergrapher.flove.core.model.music.HumWeek
import com.hypergrapher.flove.core.model.music.RoundList
import com.hypergrapher.flove.core.model.music.RoundStatus
import com.hypergrapher.flove.core.model.music.RoundVerdict
import com.hypergrapher.flove.core.model.music.SongCard
import com.hypergrapher.flove.core.model.music.SongClip
import com.hypergrapher.flove.core.model.music.WhoAnswer
import com.hypergrapher.flove.core.model.music.WhoList
import com.hypergrapher.flove.core.model.music.WhoRound
import com.hypergrapher.flove.core.network.FloveServerException
import com.hypergrapher.flove.core.network.RoundsDataSource
import java.io.File
import java.time.LocalDate

/** The server's part of the song games, in memory. The guesser gets no title before the guess, as on the server. */
class FakeRoundsDataSource(
    private val me: String = "me",
    private val partner: String = "partner",
    private val clock: Clock = TestClock(),
) : RoundsDataSource {
    /** Every round with everything in it; [list] hides what I may not see. */
    val rounds = mutableListOf<GuessRound>()
    val drafts = mutableMapOf<String, HumDraft>()
    var week = HumWeek(used = 0, limit = 3, nextMonday = LocalDate.of(2026, 12, 21))
    var error: Throwable? = null

    /** The next draft goes out, but the answer is lost on the way back. */
    var loseNextAnswer = false
    val sent = mutableListOf<String>()

    /** Whether the recording is there; `send_round` looks at the storage. */
    var hasRecording: (String) -> Boolean = { true }

    private fun failIfSet() = error?.let { throw it }

    private fun seen(round: GuessRound): GuessRound {
        val known = round.sender == me || round.status != RoundStatus.Sent
        return round.copy(
            card = round.card.takeIf { known },
            title = round.title.takeIf { known },
            artist = round.artist.takeIf { known },
            hint = round.hint.takeIf { known || round.hintUsed },
            hasHint = round.hint != null,
        )
    }

    private fun change(
        id: String,
        change: (GuessRound) -> GuessRound,
    ): GuessRound {
        failIfSet()
        val at = rounds.indexOfFirst { it.id == id }
        if (at < 0) throw FloveServerException("NOT_FOUND")
        rounds[at] = change(rounds[at])
        return rounds[at]
    }

    override suspend fun list(): RoundList {
        failIfSet()
        return RoundList(week, partnerCanPlay, rounds.map(::seen).sortedByDescending { it.sentAt })
    }

    override suspend fun create(draft: HumDraft): String {
        failIfSet()
        drafts[draft.id] = draft
        return "couple1/hums/${draft.id}.m4a"
    }

    override suspend fun send(id: String) {
        failIfSet()
        if (rounds.any { it.id == id }) return
        val draft = drafts[id] ?: throw FloveServerException("NOT_FOUND")
        val path = "couple1/hums/$id.m4a"
        if (!hasRecording(path)) throw FloveServerException("INVALID:recording")
        if (week.full) throw FloveServerException("LIMIT_REACHED:hums")
        week = week.copy(used = week.used + 1)
        sent += id
        rounds +=
            GuessRound(
                id = id,
                sender = me,
                guesser = partner,
                status = RoundStatus.Sent,
                path = path,
                durationMs = draft.durationMs,
                peaks = draft.peaks,
                hint = draft.hint,
                title = draft.title,
                artist = draft.artist,
                sentAt = clock.now(),
            )
        if (loseNextAnswer) {
            loseNextAnswer = false
            throw java.io.IOException("answer lost")
        }
    }

    override suspend fun openHint(id: String): String? = change(id) { it.copy(hintOpenedAt = clock.now()) }.hint

    override suspend fun guess(
        id: String,
        guess: String?,
    ): GuessRound =
        seen(
            change(id) {
                if (it.status != RoundStatus.Sent) throw FloveServerException("CONFLICT")
                val right = guess != null && guess.trim().equals(it.title, ignoreCase = true)
                it.copy(
                    guess = guess,
                    gaveUp = guess == null,
                    verdict = RoundVerdict.Yes.takeIf { right },
                    status = if (right || guess == null) RoundStatus.Done else RoundStatus.Guessed,
                )
            },
        )

    override suspend fun judge(
        id: String,
        verdict: RoundVerdict,
    ) {
        change(id) { it.copy(verdict = verdict, status = RoundStatus.Done) }
    }

    override suspend fun save(id: String): String {
        change(id) { it.copy(saved = true) }
        return "song-$id"
    }

    override suspend fun delete(id: String): String? {
        val path = change(id) { it }.path
        rounds.removeAll { it.id == id }
        return path
    }

    /** What every clip plays. */
    var clip = SongClip("a".repeat(22), startMs = 72_000, lengthMs = 10_000)
    var partnerCanPlay = true
    val clips = mutableListOf<ClipDraft>()
    var plays = 0

    override suspend fun sendClip(draft: ClipDraft) {
        failIfSet()
        clips += draft
        rounds +=
            GuessRound(
                id = draft.id,
                kind = GuessRound.KIND_CLIP,
                sender = me,
                guesser = partner,
                status = RoundStatus.Sent,
                startMs = draft.startMs,
                clipMs = draft.lengthMs,
                hint = draft.hint,
                title = draft.title,
                artist = draft.artist,
                card = SongCard("spotify", draft.spotifyId, draft.title, draft.artist, spotifyId = draft.spotifyId),
                sentAt = clock.now(),
            )
    }

    override suspend fun playClip(id: String): SongClip {
        val round = change(id) { it }
        plays++
        return clip.copy(startMs = round.startMs, lengthMs = round.clipLengthMs)
    }

    override suspend fun moreSeconds(id: String) {
        change(id) {
            if (it.extraUsed >= ClipRules.EXTRA_MAX) throw FloveServerException("LIMIT_REACHED:seconds")
            it.copy(extraUsed = it.extraUsed + 1)
        }
    }

    var who = WhoList(songs = 14, needed = 12)

    /** The round that `start_who_round` draws. */
    var drawn: WhoRound? = null

    /** What my partner answered, once I may see it. */
    var partnersAnswers: Map<String, WhoAnswer>? = null

    override suspend fun whoList(): WhoList {
        failIfSet()
        return who
    }

    override suspend fun startWho(): String {
        failIfSet()
        who.rounds.firstOrNull { it.waitsFor(me) }?.let { return it.id }
        val round = drawn ?: throw FloveServerException("NOT_ENOUGH:songs")
        who = who.copy(rounds = listOf(round) + who.rounds)
        return round.id
    }

    override suspend fun answerWho(
        id: String,
        answers: Map<String, WhoAnswer>,
    ): WhoRound {
        failIfSet()
        val round = who.rounds.firstOrNull { it.id == id } ?: throw FloveServerException("NOT_FOUND")
        val theirs = partnersAnswers?.let { mapOf(partner to it) }.orEmpty()
        val played = round.copy(answered = round.answered + me, answers = theirs + (me to answers))
        who = who.copy(rounds = who.rounds.map { if (it.id == id) played else it })
        return played
    }
}

/** A media volume that only counts. */
class FakeMediaSound : MediaSound {
    var volume = 9
    val volumes = mutableListOf<Int>()

    override fun mute(): Int {
        val before = volume
        change(0)
        return before
    }

    override fun restore(volume: Int) = change(volume)

    private fun change(to: Int) {
        volume = to
        volumes += to
    }
}

class FakeHumQueue : HumQueue {
    val queued = mutableListOf<String>()
    val cancelled = mutableListOf<String>()

    override fun enqueue(id: String) {
        queued += id
    }

    override fun cancel(id: String) {
        cancelled += id
    }

    override fun cancelAll() {
        queued.clear()
    }
}

/** Records nothing, but writes a file, so the way of a recording can be followed. */
class FakeMicrophone : HumMicrophone {
    var works = true
    var usable = true
    var loudness = 12_000
    var running = false
        private set
    private var interrupted: () -> Unit = {}

    /** Another app or a call takes the sound. */
    fun interrupt() = interrupted()

    override fun start(
        file: File,
        onInterrupted: () -> Unit,
    ): Boolean {
        if (!works) return false
        file.writeText("sound")
        interrupted = onInterrupted
        running = true
        return true
    }

    override fun amplitude(): Int = loudness

    override fun stop(): Boolean {
        running = false
        return usable
    }
}

class FakeHumSpeaker : HumSpeaker {
    var at: Int? = null
    val played = mutableListOf<String>()
    var events: HumSpeaker.Events? = null
        private set

    override fun play(
        source: String,
        events: HumSpeaker.Events,
    ) {
        played += source
        this.events = events
    }

    override fun position(): Int? = at

    override fun stop() {
        at = null
    }
}

val FakeTune = DevTune { DevTune.Tune(ByteArray(8) { 1 }, durationMs = 5_200, peaks = listOf(40, 80, 100, 60)) }
