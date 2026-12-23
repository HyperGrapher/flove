package com.hypergrapher.flove.core.model.games

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One of the two wishes of a check-up, with the card it belongs to. */
@Serializable
data class ExperimentWish(
    val user: String,
    @SerialName("focus_area") val focusArea: String = "",
    val wish: String,
    @SerialName("area_title") val areaTitle: String? = null,
    val icon: String? = null,
)

/** A wish we try for a week. [today] is the couple's day when the server answered. */
@Serializable
data class Experiment(
    val id: String,
    @SerialName("round_id") val roundId: String,
    val title: String,
    @SerialName("area_title") val areaTitle: String? = null,
    val icon: String? = null,
    val from: String? = null,
    @SerialName("starts_on") val startsOn: GameDay,
    @SerialName("ends_on") val endsOn: GameDay,
    val status: String = STATUS_ACTIVE,
    @SerialName("status_by") val statusBy: String? = null,
    /** This is one more week of something we already tried. */
    @SerialName("tried_before") val triedBefore: Boolean = false,
    /** Not `LocalDate.EPOCH` (Java 9): Android 8, the S7, has no such field (D-252). */
    val today: GameDay = LocalDate.ofEpochDay(0),
    val wishes: List<ExperimentWish> = emptyList(),
) {
    val tried: Boolean get() = status == STATUS_TRIED
    val notYet: Boolean get() = status == STATUS_NOT_TRIED
    val over: Boolean get() = today.isAfter(endsOn)

    /** The seven days, and where today is in them (0 to 6; past the end when the week is over). */
    val days: List<LocalDate> get() = (0..ChronoUnit.DAYS.between(startsOn, endsOn)).map(startsOn::plusDays)
    val dayIndex: Int get() = ChronoUnit.DAYS.between(startsOn, today).toInt()

    companion object {
        const val DAYS = 7
        const val STATUS_ACTIVE = "active"
        const val STATUS_TRIED = "tried"
        const val STATUS_NOT_TRIED = "not_tried"
        const val STATUS_CHANGED = "changed"
    }
}

/** Different cards we both answered in an area, and how many Know Me guesses landed there. */
@Serializable
data class AreaKnown(
    val explored: Int = 0,
    val same: Int = 0,
    val total: Int = 0,
)

/** Something one of us did not know about the other: what [about] answered. */
@Serializable
data class LearnedThing(
    val id: String,
    @SerialName("round_id") val roundId: String,
    val about: String,
    val value: GameValue,
    val kind: String = "",
    val area: String = "",
    val body: PromptBody = PromptBody(),
    val at: GameTime = Instant.EPOCH,
)

@Serializable
data class Strength(
    val title: String,
    val icon: String? = null,
    val area: String = "",
)

@Serializable
data class SharedWishItem(
    val id: String,
    @SerialName("round_id") val roundId: String,
    val title: String,
    val icon: String? = null,
    val area: String = "",
    val at: GameTime = Instant.EPOCH,
    /** The prompt behind it: the bucket item made from it has the same key (M16). */
    val key: String? = null,
)

/** `learned_summary()`. A free couple has no lists, only the love map, the counts and the experiment. */
@Serializable
data class LearnedSummary(
    val premium: Boolean = false,
    val story: GameStory = GameStory(),
    val areas: Map<String, AreaKnown> = emptyMap(),
    val learned: List<LearnedThing>? = null,
    val strengths: List<Strength>? = null,
    @SerialName("strength_count") val strengthCount: Int = 0,
    val wishes: List<SharedWishItem>? = null,
    val experiment: Experiment? = null,
)

/** One petal of the love map. [explored] is 0 to 1; [inSync] is null until a guess was made in the area. */
data class MapPetal(
    val area: String,
    val explored: Float,
    val inSync: Float?,
    val known: AreaKnown,
)

object LoveMapRules {
    /** The 13 areas in the order they go around the flower (docs/design/13-explore-games.md §3). */
    val AREAS =
        listOf(
            "love_map",
            "fondness",
            "support",
            "communication",
            "conflict_repair",
            "fun_play",
            "novelty",
            "affection",
            "trust",
            "shared_dreams",
            "everyday_life",
            "family_friends",
            "distance",
        )

    /** Eight cards fill a petal. More prompts will come, so a share of all of them would make the flower shrink. */
    private const val FULL_PETAL = 8f

    /** The headline names areas only with this many guesses, so one lucky guess is not a strong point. */
    private const val ENOUGH_GUESSES = 3
    private const val GOOD_SHARE = 0.6f

    fun petals(areas: Map<String, AreaKnown>): List<MapPetal> =
        AREAS.map { area ->
            val known = areas[area] ?: AreaKnown()
            MapPetal(
                area = area,
                explored = (known.explored / FULL_PETAL).coerceAtMost(1f),
                inSync = if (known.total == 0) null else known.same.toFloat() / known.total,
                known = known,
            )
        }

    /** The one or two areas where our guesses land most often. */
    fun best(areas: Map<String, AreaKnown>): List<String> =
        petals(areas)
            .filter { it.known.total >= ENOUGH_GUESSES && (it.inSync ?: 0f) >= GOOD_SHARE }
            .sortedWith(compareByDescending<MapPetal> { it.inSync }.thenByDescending { it.known.total })
            .take(2)
            .map { it.area }
}
