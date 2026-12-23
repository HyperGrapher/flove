package com.hypergrapher.flove.core.model.games

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/*
 * What the game functions return (docs/design/02-backend.md §4.10). The same shapes are read from the server and kept
 * as JSON in Room, so there is one set of classes. Every field a later server might leave out has a default.
 */

/** A timestamp as Postgres writes it into JSON (`2026-12-22T19:04:05.123456+00:00`). */
object InstantSerializer : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("Instant", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Instant = OffsetDateTime.parse(decoder.decodeString()).toInstant()

    override fun serialize(
        encoder: Encoder,
        value: Instant,
    ) = encoder.encodeString(value.toString())
}

typealias GameTime =
    @Serializable(with = InstantSerializer::class)
    Instant

/** A day as Postgres writes it (`2026-12-22`). */
object DaySerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())

    override fun serialize(
        encoder: Encoder,
        value: LocalDate,
    ) = encoder.encodeString(value.toString())
}

typealias GameDay =
    @Serializable(with = DaySerializer::class)
    LocalDate

/** An answer: exactly one field is set, by the prompt's kind. `who` is the answerer's view ("me" is the answerer). */
@Serializable
data class GameValue(
    val option: String? = null,
    val n: Int? = null,
    val who: String? = null,
    val text: String? = null,
    /** A top three: option keys, the favourite first. */
    val top: List<String>? = null,
    val consent: String? = null,
)

/** Two totals of the same thing ("in sync on 5 of 8"). */
@Serializable
data class SyncCount(
    val same: Int = 0,
    val total: Int = 0,
)

/** One card of a result: the verdict per card, or per guesser in Know Me (null: passed or deleted). */
@Serializable
data class ResultItem(
    val id: String,
    val verdict: String? = null,
    val guesses: Map<String, String?> = emptyMap(),
)

/** One thing learned in Know Me: what [about] answered on the card [id]. */
@Serializable
data class LearnedItem(
    val id: String,
    val about: String,
    val value: GameValue,
)

/** The stored result of a finished round (`private.game_results`). Which numbers are set depends on the type. */
@Serializable
data class GameSummary(
    val count: Int = 0,
    val total: Int = 0,
    val new: Int = 0,
    val debates: Int = 0,
    @SerialName("both_me") val bothMe: Int = 0,
    val differ: Int = 0,
    val items: List<ResultItem> = emptyList(),
    val learned: List<LearnedItem> = emptyList(),
    /** Same Page: the one card worth a chat. */
    val gap: String? = null,
    /** Check-up: we both picked the same area. */
    val match: Boolean = false,
    /** Check-up: we both rated most areas low, so the results open with a calm note. */
    val gentle: Boolean = false,
)

/** A round as cards, lists and headers show it, from my side. [summary] is there once it is finished. */
@Serializable
data class RoundCard(
    val id: String,
    @SerialName("type") val typeKey: String,
    val deck: String,
    val title: String,
    val art: String? = null,
    val flow: String = GameDeck.FLOW_STANDARD,
    val mode: String = MODE_ASYNC,
    val status: String = STATUS_ACTIVE,
    @SerialName("depth_cap") val depthCap: Int = 2,
    val size: Int = 0,
    @SerialName("started_by") val startedBy: String? = null,
    @SerialName("created_at") val createdAt: GameTime = Instant.EPOCH,
    @SerialName("completed_at") val completedAt: GameTime? = null,
    @SerialName("my_done") val myDone: Int = 0,
    @SerialName("partner_done") val partnerDone: Int = 0,
    @SerialName("my_finished_at") val myFinishedAt: GameTime? = null,
    @SerialName("partner_finished_at") val partnerFinishedAt: GameTime? = null,
    @SerialName("my_revealed_at") val myRevealedAt: GameTime? = null,
    @SerialName("can_nudge") val canNudge: Boolean = false,
    /** Cards that are already open in a round that opens card by card. */
    val opened: Int = 0,
    val summary: GameSummary? = null,
    val reactions: Int = 0,
    val threads: Int = 0,
) {
    val type: GameType? get() = GameType.fromKey(typeKey)
    val live: Boolean get() = mode == MODE_LIVE
    val active: Boolean get() = status == STATUS_ACTIVE
    val complete: Boolean get() = status == STATUS_COMPLETE
    val myTurn: Boolean get() = active && myFinishedAt == null

    /** Cards open one by one, not all at the end: live rounds, and Deep Talk always. */
    val perPrompt: Boolean get() = live || typeKey == GameType.DeepTalk.key

    /** Grow Together's check-up: rate every area, pick one, write a wish. */
    val checkUp: Boolean get() = flow == GameDeck.FLOW_CHECKUP

    /** Wishes and ratings: only what both share is ever shown, never the partner's answers card by card. */
    val sharedOnly: Boolean get() = checkUp || typeKey == GameType.WishList.key

    companion object {
        const val MODE_ASYNC = "async"
        const val MODE_LIVE = "live"
        const val STATUS_ACTIVE = "active"
        const val STATUS_COMPLETE = "complete"
        const val STATUS_ENDED = "ended"
    }
}

@Serializable
data class GameDeck(
    val key: String,
    @SerialName("type") val typeKey: String,
    val title: String,
    val description: String = "",
    val premium: Boolean = false,
    val art: String? = null,
    val flow: String = FLOW_STANDARD,
    /** The lowest comfort level with enough prompts for a round; null when no level has. */
    @SerialName("opens_at") val opensAt: Int? = null,
    /** A check-up of a free couple: the day the next one opens, null when it is open now. */
    @SerialName("free_from") val freeFrom: GameDay? = null,
    val total: Int = 0,
    val seen: Int = 0,
    val eligible: Int = 0,
    /** Unseen prompts within the couple's shared comfort level. */
    val fresh: Int = 0,
    @SerialName("new_since_last") val newSinceLast: Int = 0,
    @SerialName("min_depth") val minDepth: Int = 1,
    @SerialName("max_depth") val maxDepth: Int = 1,
    @SerialName("last_played_at") val lastPlayedAt: GameTime? = null,
    @SerialName("open_round") val openRound: String? = null,
) {
    val type: GameType? get() = GameType.fromKey(typeKey)

    /** A round needs four prompts within the shared level (`FLOVE:DECK_EMPTY`). */
    val playable: Boolean get() = eligible >= MIN_ROUND
    val checkUp: Boolean get() = flow == FLOW_CHECKUP

    companion object {
        const val FLOW_STANDARD = "standard"
        const val FLOW_CHECKUP = "checkup"
        const val MIN_ROUND = 4
    }
}

@Serializable
data class GameTypeInfo(
    val key: String,
    @SerialName("round_size") val roundSize: Int,
    @SerialName("live_ok") val liveOk: Boolean = false,
)

@Serializable
data class TrendPoint(
    val at: GameTime,
    val count: Int,
    val total: Int,
)

/** Team numbers since the first round; [trend] is Know Me's guesses in sync per round, oldest first. */
@Serializable
data class GameStory(
    val rounds: Int = 0,
    val learned: Int = 0,
    /** Wishes we both said yes to. */
    val wishes: Int = 0,
    val reactions: Int = 0,
    val trend: List<TrendPoint> = emptyList(),
)

/** `explore_state()`: everything the Explore tab and the type pages show. */
@Serializable
data class ExploreState(
    val premium: Boolean = false,
    /** The level both of us go up to: the lower one. The partner's own level is never sent. */
    val comfort: Int = 2,
    @SerialName("my_comfort") val myComfort: Int = 2,
    val types: List<GameTypeInfo> = emptyList(),
    val decks: List<GameDeck> = emptyList(),
    val open: List<RoundCard> = emptyList(),
    val reveal: List<RoundCard> = emptyList(),
    val recent: List<RoundCard> = emptyList(),
    val story: GameStory = GameStory(),
)

@Serializable
data class PromptOption(
    val key: String,
    val label: String,
    val icon: String? = null,
)

/** The texts of a prompt as they were asked (English, D-G13). `{partner}` stands for the partner's name. */
@Serializable
data class PromptBody(
    val self: String = "",
    val guess: String? = null,
    val hint: String? = null,
    /** The two ends of a slider. */
    val low: String? = null,
    val high: String? = null,
    /** Wishes and check-up areas have one icon of their own. */
    val icon: String? = null,
    val options: List<PromptOption> = emptyList(),
) {
    fun labelOf(key: String?): String? = options.firstOrNull { it.key == key }?.label
}

@Serializable
data class GameAnswer(
    val value: GameValue? = null,
    val passed: Boolean = false,
    val deleted: Boolean = false,
    /** Kept out of insights; only ever set on my own answers. */
    val private: Boolean = false,
)

/** One card of a round: what was asked, my answers, and the partner's once the card is open. */
@Serializable
data class RoundPrompt(
    val id: String,
    /** The prompt's stable name; a check-up stores the area to grow by it. */
    val key: String = "",
    val position: Int = 0,
    val kind: String = "choice",
    val depth: Int = 1,
    val area: String = "",
    val special: String? = null,
    val body: PromptBody = PromptBody(),
    val open: Boolean = false,
    @SerialName("partner_done") val partnerDone: Boolean = false,
    /** By role: [ROLE_SELF], and [ROLE_GUESS] in Know Me. */
    val mine: Map<String, GameAnswer> = emptyMap(),
    val theirs: Map<String, GameAnswer> = emptyMap(),
    @SerialName("my_reaction") val myReaction: String? = null,
    @SerialName("partner_reaction") val partnerReaction: String? = null,
    val messages: Int = 0,
) {
    fun answeredBy(roles: List<String>): Boolean = roles.all { it in mine }

    companion object {
        const val ROLE_SELF = "self"
        const val ROLE_GUESS = "guess"
        const val SPECIAL_PAUSE_WORD = "pause_word"
    }
}

/** The check-up's second half: the area to grow (a prompt's key) and the wish for it. */
@Serializable
data class GrowthWish(
    @SerialName("focus_area") val focusArea: String,
    val wish: String,
)

/** My wish, and the partner's once both have finished. */
@Serializable
data class Growth(
    val mine: GrowthWish? = null,
    val theirs: GrowthWish? = null,
)

/** What `get_round` adds to the card. */
@Serializable
data class RoundBody(
    val prompts: List<RoundPrompt> = emptyList(),
    @SerialName("deck_info") val deckInfo: GameDeck? = null,
    /** Know Me: guesses in sync per area over all our rounds. */
    @SerialName("area_sync") val areaSync: Map<String, SyncCount>? = null,
    val growth: Growth? = null,
    val experiment: Experiment? = null,
    /** Another check-up's experiment, started after this round, is running. */
    @SerialName("newer_experiment") val newerExperiment: Boolean = false,
    /** The couple's pause word, once one was chosen. */
    @SerialName("pause_word") val pauseWord: String? = null,
)

@Serializable
data class GameRound(
    val card: RoundCard,
    val body: RoundBody,
) {
    val prompts: List<RoundPrompt> get() = body.prompts
    val roles: List<String>
        get() =
            if (card.typeKey == GameType.KnowMe.key) {
                listOf(RoundPrompt.ROLE_SELF, RoundPrompt.ROLE_GUESS)
            } else {
                listOf(RoundPrompt.ROLE_SELF)
            }

    fun prompt(id: String): RoundPrompt? = prompts.firstOrNull { it.id == id }
}

@Serializable
data class DeckPrompt(
    val text: String,
    val depth: Int = 1,
    val area: String = "",
)

/** `deck_prompts`: what we had, up to three teasers, and how many more there are. */
@Serializable
data class DeckPrompts(
    val deck: GameDeck,
    val seen: List<DeckPrompt> = emptyList(),
    val teasers: List<DeckPrompt> = emptyList(),
    val remaining: Int = 0,
)

/** Rounds per type key, and every Know Me round with its guesses in sync, oldest first. */
@Serializable
data class GameTimeline(
    @SerialName("by_type") val byType: Map<String, Int> = emptyMap(),
    @SerialName("know_me") val knowMe: List<TrendPoint> = emptyList(),
)

/** `game_history`: a page of finished rounds, newest first. [hidden] rounds need Premium. */
@Serializable
data class GameHistory(
    val rounds: List<RoundCard> = emptyList(),
    val hidden: Int = 0,
    val story: GameStory = GameStory(),
    /** The charts: Premium, and only with the first page. */
    val timeline: GameTimeline? = null,
)
