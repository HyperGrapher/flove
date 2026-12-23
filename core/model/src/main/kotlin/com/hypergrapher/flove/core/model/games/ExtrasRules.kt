package com.hypergrapher.flove.core.model.games

import java.time.Duration
import java.time.Instant

/** Where this week's check-in stands, for its card and its screen. */
enum class CheckInStage { Start, Continue, PartnerFirst, Waiting, Reveal, Done }

object CheckInRules {
    /** [draft] is what I answered on this phone and have not finished. */
    fun stage(
        checkIn: CheckIn?,
        draft: Map<String, CheckInValue> = emptyMap(),
    ): CheckInStage =
        when {
            checkIn == null -> CheckInStage.Start
            checkIn.open -> if (checkIn.revealed) CheckInStage.Done else CheckInStage.Reveal
            checkIn.mineDone -> CheckInStage.Waiting
            checkIn.partnerDone -> CheckInStage.PartnerFirst
            draft.isNotEmpty() || checkIn.cards.any { it.mine != null } -> CheckInStage.Continue
            else -> CheckInStage.Start
        }

    /**
     * The check-in Explore talks about. Last week's comes first while I can still finish it, then one that opened and
     * that I have not looked at. One that waits for the other stays too, until this week's has begun.
     */
    fun current(state: ExtrasState): CheckIn? {
        val now = state.checkin
        val late = state.lateCheckin
        val begun = now != null && (now.mineDone || now.partnerDone)
        return when {
            late != null && !late.mineDone -> late
            state.lastCheckin?.let { it.open && !it.revealed } == true && now?.mineDone != true -> state.lastCheckin
            late != null && !begun -> late
            else -> now
        }
    }

    /** Explore puts it on top when there is something for me to do or to open. */
    fun needsMe(stage: CheckInStage): Boolean =
        stage == CheckInStage.Reveal || stage == CheckInStage.PartnerFirst || stage == CheckInStage.Continue

    /** What I said, the phone's answers over the server's. */
    fun answers(
        checkIn: CheckIn,
        draft: Map<String, CheckInValue?>,
    ): Map<String, CheckInValue> =
        checkIn.cards
            .mapNotNull { card ->
                val key = card.question.key
                (if (key in draft) draft[key] else card.mine)?.let { key to it }
            }.toMap()

    /** The first question that needs an answer and has none; null when all have one. */
    fun firstMissing(
        checkIn: CheckIn,
        answers: Map<String, CheckInValue>,
    ): String? =
        checkIn.cards
            .map { it.question }
            .firstOrNull { !it.optional && it.key !in answers }
            ?.key

    /** The headline over the reveal, from the first hearts question: how close we both felt. */
    fun closeness(checkIn: CheckIn): Closeness {
        val card = checkIn.cards.firstOrNull { it.question.kind == CheckInQuestion.HEARTS }
        val mine = card?.mine?.n
        val theirs = card?.theirs?.n
        return when {
            mine == null || theirs == null -> Closeness.Open
            mine >= CLOSE && theirs >= CLOSE -> Closeness.BothClose
            mine < MIDDLE && theirs < MIDDLE -> Closeness.BothFar
            else -> Closeness.Open
        }
    }

    enum class Closeness { BothClose, BothFar, Open }

    private const val CLOSE = 4
    private const val MIDDLE = 3
}

object CupRules {
    const val MAX = 5

    /** The ways the two have in common near the top, mine first. */
    fun shared(
        mine: CupResult,
        partner: CupResult,
    ): List<String> = mine.top3.filter { it in partner.top3 }

    /**
     * How full a cup looks: every way counts, so it is the share of all hearts. It is a picture, never a number on
     * screen.
     */
    fun fill(result: CupResult): Float =
        if (result.scores.isEmpty()) {
            0f
        } else {
            result.scores.values.sum() / (MAX.toFloat() * result.scores.size)
        }

    /** The three ways with the most hearts; the earlier way of the list wins a tie (the server counts the same way). */
    fun top3(
        ways: List<CupWay>,
        scores: Map<String, Int>,
    ): List<String> =
        ways
            .filter { (scores[it.key] ?: 0) > 0 }
            .sortedByDescending { scores.getValue(it.key) }
            .take(TOP)
            .map { it.key }

    private const val TOP = 3
}

enum class BucketFilter { All, ToDo, Done }

/** Something we both want, on its way to the bucket list: [source] and [key] say where it comes from. */
data class BucketWish(
    val title: String,
    val source: String,
    val key: String?,
)

/** What a wish or a match can say about itself (D-228). */
enum class WishState { Open, Planned, OnList, Done }

object BucketRules {
    const val TITLE_MAX = 120

    /** To do first, newest first; then what is done, the latest first. */
    fun list(
        items: List<BucketItem>,
        filter: BucketFilter,
    ): List<BucketItem> {
        val todo = items.filterNot { it.done }.sortedByDescending { it.createdAt }
        val done = items.filter { it.done }.sortedByDescending { it.doneAt }
        return when (filter) {
            BucketFilter.All -> todo + done
            BucketFilter.ToDo -> todo
            BucketFilter.Done -> done
        }
    }

    fun item(
        state: ExtrasState?,
        source: String,
        key: String?,
    ): BucketItem? = state?.bucket?.firstOrNull { key != null && it.source == source && it.sourceKey == key }

    /** Done wins over a date in the calendar, and that over being on the list. */
    fun wishState(
        state: ExtrasState?,
        source: String,
        key: String?,
        title: String,
    ): WishState {
        val item = item(state, source, key)
        return when {
            item?.done == true -> WishState.Done
            state?.plans?.any { it.title.equals(title, ignoreCase = true) } == true -> WishState.Planned
            item != null -> WishState.OnList
            else -> WishState.Open
        }
    }

    fun wishState(
        state: ExtrasState?,
        wish: BucketWish,
    ): WishState = wishState(state, wish.source, wish.key, wish.title)

    /** A shared pick of a Same Page card: the card and the option. */
    fun pickKey(
        promptKey: String,
        option: String,
    ): String = "$promptKey:$option"
}

object MatchRules {
    /** After a partner's long evening of swiping the newest few are a moment each; the rest are in the list. */
    const val AT_ONCE = 3

    /** Matches I have not been shown, the newest first. */
    fun unseen(
        matches: List<DateIdea>,
        seen: Set<String>,
    ): List<DateIdea> = matches.filterNot { it.id in seen }.sortedByDescending { it.at }

    /** What counts as shown once [shown] was. */
    fun seenAfter(
        matches: List<DateIdea>,
        seen: Set<String>,
        shown: String,
    ): Set<String> = seen + shown + unseen(matches, seen).drop(AT_ONCE).map { it.id }

    /** On a phone that never opened Date ideas: what matched long ago is no news. */
    fun firstSeen(
        matches: List<DateIdea>,
        now: Instant,
    ): Set<String> = matches.filter { it.at?.isAfter(now.minus(NEWS)) != true }.map { it.id }.toSet()

    private val NEWS = Duration.ofDays(1)
}
