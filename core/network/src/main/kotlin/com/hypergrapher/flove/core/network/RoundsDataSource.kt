package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.music.ClipDraft
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.HumDraft
import com.hypergrapher.flove.core.model.music.RoundList
import com.hypergrapher.flove.core.model.music.RoundVerdict
import com.hypergrapher.flove.core.model.music.SongClip
import com.hypergrapher.flove.core.model.music.WhoAnswer
import com.hypergrapher.flove.core.model.music.WhoList
import com.hypergrapher.flove.core.model.music.WhoRound
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import javax.inject.Inject

/**
 * The guessing rounds of "Hum it" and "Guess the song", and "Who sent it?" (docs/design/02-backend.md 4.13). Everything
 * is a function.
 */
@Suppress("TooManyFunctions") // one per function of the server
interface RoundsDataSource {
    /** `round_list`: the newest 200 and how many hums are left this week. */
    suspend fun list(): RoundList

    /**
     * `create_round`: a draft nobody sees yet; answers with the path for the recording. The same [HumDraft.id] twice is
     * one draft.
     */
    suspend fun create(draft: HumDraft): String

    /** `send_round`, once the recording is there. Fails with `LIMIT_REACHED:hums`. */
    suspend fun send(id: String)

    /** `open_hint`: the guesser only. */
    suspend fun openHint(id: String): String?

    /** `guess_round`: the only guess; null gives up. Answers with the round and its title. */
    suspend fun guess(
        id: String,
        guess: String?,
    ): GuessRound

    /** `judge_round`: the sender only. */
    suspend fun judge(
        id: String,
        verdict: RoundVerdict,
    )

    /** `save_round`: into Our songs. Answers with the song's id. */
    suspend fun save(id: String): String

    /** `delete_round`: the sender only. Answers with the path of the recording, which the app deletes next. */
    suspend fun delete(id: String): String?

    /** `send_clip`: the same [ClipDraft.id] twice is one round. */
    suspend fun sendClip(draft: ClipDraft)

    /** `play_clip`: what Spotify needs for one play. */
    suspend fun playClip(id: String): SongClip

    /** `more_seconds`: the guesser only, twice at most. */
    suspend fun moreSeconds(id: String)

    /** `who_list`: the newest 20 rounds, and whether there are songs enough. */
    suspend fun whoList(): WhoList

    /** `start_who_round`: answers with a round that waits for me, a new one if there is none. */
    suspend fun startWho(): String

    /** `answer_who_round`: once, about all five. */
    suspend fun answerWho(
        id: String,
        answers: Map<String, WhoAnswer>,
    ): WhoRound
}

private val roundsJson = Json { ignoreUnknownKeys = true }

class SupabaseRoundsDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : RoundsDataSource {
        private suspend fun ask(
            function: String,
            args: JsonObjectBuilder.() -> Unit = {},
        ): String =
            supabase
                .requireClient()
                .postgrest
                .rpc(function, buildJsonObject(args))
                .data

        override suspend fun list(): RoundList = roundsJson.decodeFromString(ask("round_list"))

        override suspend fun create(draft: HumDraft): String =
            roundsJson.decodeFromString(
                ask("create_round") {
                    put("p_id", draft.id)
                    put("p_title", draft.title)
                    put("p_artist", draft.artist)
                    put("p_hint", draft.hint)
                    put("p_duration_ms", draft.durationMs)
                    putJsonArray("p_peaks") { draft.peaks.forEach { add(it) } }
                },
            )

        override suspend fun send(id: String) {
            ask("send_round") { put("p_id", id) }
        }

        override suspend fun openHint(id: String): String? =
            roundsJson.decodeFromString(String.serializer().nullable, ask("open_hint") { put("p_id", id) })

        override suspend fun guess(
            id: String,
            guess: String?,
        ): GuessRound =
            roundsJson.decodeFromString(
                ask("guess_round") {
                    put("p_id", id)
                    put("p_guess", guess)
                },
            )

        override suspend fun judge(
            id: String,
            verdict: RoundVerdict,
        ) {
            ask("judge_round") {
                put("p_id", id)
                put("p_verdict", verdict.key)
            }
        }

        override suspend fun save(id: String): String =
            roundsJson.decodeFromString(ask("save_round") { put("p_id", id) })

        override suspend fun delete(id: String): String? =
            roundsJson.decodeFromString(String.serializer().nullable, ask("delete_round") { put("p_id", id) })

        override suspend fun sendClip(draft: ClipDraft) {
            ask("send_clip") {
                put("p_id", draft.id)
                put("p_spotify_id", draft.spotifyId)
                put("p_title", draft.title)
                put("p_artist", draft.artist)
                put("p_hint", draft.hint)
                put("p_start_ms", draft.startMs)
                put("p_clip_ms", draft.lengthMs)
            }
        }

        override suspend fun playClip(id: String): SongClip =
            roundsJson.decodeFromString(ask("play_clip") { put("p_id", id) })

        override suspend fun moreSeconds(id: String) {
            ask("more_seconds") { put("p_id", id) }
        }

        override suspend fun whoList(): WhoList = roundsJson.decodeFromString(ask("who_list"))

        override suspend fun startWho(): String = roundsJson.decodeFromString(ask("start_who_round"))

        override suspend fun answerWho(
            id: String,
            answers: Map<String, WhoAnswer>,
        ): WhoRound =
            roundsJson.decodeFromString(
                ask("answer_who_round") {
                    put("p_id", id)
                    putJsonObject("p_answers") {
                        answers.forEach { (song, answer) ->
                            putJsonObject(song) {
                                put("who", answer.who)
                                put("month", answer.month.toString())
                            }
                        }
                    }
                },
            )
    }
