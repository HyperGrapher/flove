package com.hypergrapher.flove.core.model.games

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

/*
 * Explore's extras (M16, docs/design/13-explore-games.md §9): the weekly check-in, date ideas, What fills your cup, the
 * bucket list and the repair guide. The same shapes come from the server and stay as JSON in Room.
 */

/** A check-in question. `{partner}` and `{experiment}` in its texts are filled in by the app. */
@Serializable
data class CheckInQuestion(
    val key: String,
    val kind: String,
    val area: String = "",
    val self: String,
    val reveal: String,
    val low: String? = null,
    val high: String? = null,
    val hint: String? = null,
) {
    /** Hearts and the experiment need an answer; words may stay empty. */
    val optional: Boolean get() = kind == TEXT

    companion object {
        const val HEARTS = "hearts"
        const val TEXT = "text"
        const val EXPERIMENT = "experiment"
    }
}

/** One answer; exactly one field is set, by the question's kind. */
@Serializable
data class CheckInValue(
    val n: Int? = null,
    val text: String? = null,
    val tried: String? = null,
) {
    companion object {
        const val YES = "yes"
        const val NOT_YET = "not_yet"
        const val CHANGE = "change"
    }
}

@Serializable
data class CheckInCard(
    val id: String,
    val question: CheckInQuestion,
    val mine: CheckInValue? = null,
    /** Null until we are both done; then null means that the other left it empty. */
    val theirs: CheckInValue? = null,
    @SerialName("my_reaction") val myReaction: String? = null,
    @SerialName("partner_reaction") val partnerReaction: String? = null,
    val messages: Int = 0,
)

@Serializable
data class CheckInExperiment(
    val id: String,
    val title: String,
    val from: String? = null,
    val status: String = Experiment.STATUS_ACTIVE,
    @SerialName("ends_on") val endsOn: GameDay = LocalDate.ofEpochDay(0),
    /** Only the newest check-in that asked about it offers one more week. */
    val extendable: Boolean = true,
)

@Serializable
data class CheckIn(
    val id: String,
    val week: String,
    val monday: GameDay,
    /** We are both done, so both answers are here. */
    val open: Boolean = false,
    @SerialName("mine_done_at") val mineDoneAt: GameTime? = null,
    @SerialName("partner_done_at") val partnerDoneAt: GameTime? = null,
    val revealed: Boolean = false,
    /** Its week is over and one of us finished it: until then the other still can. Null otherwise. */
    @SerialName("late_until") val lateUntil: GameTime? = null,
    val cards: List<CheckInCard> = emptyList(),
    val experiment: CheckInExperiment? = null,
) {
    val mineDone: Boolean get() = mineDoneAt != null
    val partnerDone: Boolean get() = partnerDoneAt != null
    val late: Boolean get() = lateUntil != null
}

/** One of the seven ways of feeling loved. */
@Serializable
data class CupWay(
    val key: String,
    val icon: String,
    val title: String,
    val text: String,
    @SerialName("from_afar") val fromAfar: String = "",
    val ideas: List<String> = emptyList(),
)

@Serializable
data class CupResult(
    val scores: Map<String, Int> = emptyMap(),
    val top3: List<String> = emptyList(),
    val at: GameTime = Instant.EPOCH,
)

@Serializable
data class CupState(
    val mine: CupResult? = null,
    /** Null until I have taken it too. */
    val partner: CupResult? = null,
    @SerialName("partner_done") val partnerDone: Boolean = false,
    /** My own, newest first. */
    val earlier: List<CupResult> = emptyList(),
)

@Serializable
data class DateIdea(
    val id: String,
    val key: String,
    val title: String,
    val text: String,
    val icon: String = "heart",
    val duration: String = "",
    val tags: List<String> = emptyList(),
    val premium: Boolean = false,
    val sort: Int = 0,
    /** When we both had said yes (matches only). */
    val at: GameTime? = null,
) {
    val apart: Boolean get() = TAG_APART in tags && TAG_TOGETHER !in tags

    companion object {
        const val TAG_APART = "apart"
        const val TAG_TOGETHER = "together"
        const val TAG_FREE = "free"
        const val TAG_HOME = "at_home"
        const val YES = "yes"
        const val MAYBE = "maybe"
        const val NO = "no"
    }
}

@Serializable
data class DateIdeas(
    val ideas: List<DateIdea> = emptyList(),
    /** We live apart: what works apart comes first. */
    val apart: Boolean = false,
    val premium: Boolean = false,
    /** Premium ideas I have not voted on, 0 with Premium. */
    val locked: Int = 0,
)

@Serializable
data class BucketItem(
    val id: String,
    val title: String,
    val source: String = MANUAL,
    @SerialName("source_key") val sourceKey: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: GameTime = Instant.EPOCH,
    @SerialName("done_at") val doneAt: GameTime? = null,
    @SerialName("done_by") val doneBy: String? = null,
) {
    val done: Boolean get() = doneAt != null

    companion object {
        const val MANUAL = "manual"
        const val WISH_LIST = "wish_list"
        const val SAME_PAGE = "same_page"
        const val DATE_IDEA = "date_idea"
    }
}

/** Something that is in our calendar, by its title. */
@Serializable
data class PlannedThing(
    val title: String,
    val at: GameTime,
)

@Serializable
data class RepairStep(
    val key: String,
    val icon: String,
    val name: String,
    val title: String,
    val text: String,
    val words: String,
)

/** `extras_state()`. */
@Serializable
data class ExtrasState(
    val week: String = "",
    val monday: GameDay = LocalDate.ofEpochDay(0),
    val today: GameDay = LocalDate.ofEpochDay(0),
    val checkin: CheckIn? = null,
    @SerialName("last_checkin") val lastCheckin: CheckIn? = null,
    /** Last week's, finished by one of us and not yet by the other. */
    @SerialName("late_checkin") val lateCheckin: CheckIn? = null,
    @SerialName("experiment_week") val experimentWeek: Boolean = false,
    val cup: CupState = CupState(),
    val ways: List<CupWay> = emptyList(),
    val matches: List<DateIdea> = emptyList(),
    @SerialName("ideas_left") val ideasLeft: Int = 0,
    val bucket: List<BucketItem> = emptyList(),
    val plans: List<PlannedThing> = emptyList(),
    val steps: List<RepairStep> = emptyList(),
    @SerialName("pause_word") val pauseWord: String? = null,
) {
    /** Every check-in the state brings along. */
    val checkIns: List<CheckIn> get() = listOfNotNull(checkin, lateCheckin, lastCheckin)

    fun way(key: String): CupWay? = ways.firstOrNull { it.key == key }
}
