package com.hypergrapher.flove.core.network

import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.HumDraft
import com.hypergrapher.flove.core.model.music.RoundList
import com.hypergrapher.flove.core.model.music.RoundVerdict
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
import javax.inject.Inject

/** The guessing rounds of "Hum it" (docs/design/02-backend.md 4.13). Everything is a function. */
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
    }
