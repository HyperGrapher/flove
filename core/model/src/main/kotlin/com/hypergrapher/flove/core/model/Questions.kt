package com.hypergrapher.flove.core.model

import java.time.Instant
import java.time.LocalDate

/** The four kinds of daily question (docs/design/02-backend.md 4.2). */
enum class QuestionKind(
    val wire: String,
) {
    Guess("guess"),
    PickOne("pick_one"),
    YesNo("yes_no"),
    Write("write"),
    ;

    /** Guess, pick one and yes/no are answered with an index; only [Write] has text and no match. */
    val isChoice: Boolean get() = this != Write

    companion object {
        fun fromWire(value: String): QuestionKind = entries.firstOrNull { it.wire == value } ?: Write
    }
}

/** One of today's four questions, in the caller's language, with who has answered it (never the answers). */
data class DailyItem(
    val itemId: String,
    val setId: String,
    val position: Int,
    val questionId: String,
    val key: String,
    val kind: QuestionKind,
    val prompt: String,
    /** Empty for yes/no (fixed by the app) and write. */
    val options: List<String>,
    val mine: Boolean,
    val theirs: Boolean,
)

data class DailySet(
    val id: String,
    val day: LocalDate,
    val nextDayStart: Instant,
    val items: List<DailyItem>,
)

/** An answer that the reveal rule let through: mine, or my partner's after I answered the same question. */
data class Answer(
    val setId: String,
    val questionId: String,
    val userId: String,
    val choice: Int?,
    val text: String?,
)

data class ThreadMessage(
    val id: String,
    val subjectId: String,
    val authorId: String,
    val body: String,
    val createdAt: Instant,
)

/** How a question card looks on the Questions screen. */
enum class CardState { Open, Waiting, Revealed }

val DailyItem.cardState: CardState
    get() =
        when {
            mine && theirs -> CardState.Revealed
            mine -> CardState.Waiting
            else -> CardState.Open
        }

/** Substitutes the partner's name for `{partner}`; the server never does this (names are not in the catalog). */
fun String.withPartner(name: String): String = replace("{partner}", name)

/** The position of the first card I have not answered, or null when I am done. The card to expand next. */
fun List<DailyItem>.firstOpenPosition(): Int? = sortedBy { it.position }.firstOrNull { !it.mine }?.position

/** Whether two revealed answers match: for the choice kinds the same index, never for [QuestionKind.Write]. */
fun answersMatch(
    kind: QuestionKind,
    mine: Answer,
    theirs: Answer,
): Boolean = kind.isChoice && mine.choice != null && mine.choice == theirs.choice

/** What Home's Today card says and does. */
sealed interface TodayCardState {
    data object Start : TodayCardState

    data class Continue(
        val answered: Int,
        val total: Int,
    ) : TodayCardState

    data object SeeAnswers : TodayCardState

    data object WaitingForPartner : TodayCardState
}

fun DailySet.todayCardState(): TodayCardState {
    val total = items.size
    val mine = items.count { it.mine }
    val theirs = items.count { it.theirs }
    return when {
        total == 0 || mine == 0 -> TodayCardState.Start
        mine < total -> TodayCardState.Continue(mine, total)
        theirs == total -> TodayCardState.SeeAnswers
        else -> TodayCardState.WaitingForPartner
    }
}

/** Milliseconds until the couple day changes (never negative), so the screens refresh when a new set is due. */
fun millisUntil(
    nextDayStart: Instant,
    now: Instant,
): Long = (nextDayStart.toEpochMilli() - now.toEpochMilli()).coerceAtLeast(0L)

/** What one partner answered to a past question: an index for the choice kinds, text for [QuestionKind.Write]. */
data class HistoryAnswer(
    val choice: Int?,
    val text: String?,
)

/** A past question that both of us answered (premium history, M06). */
data class HistoryItem(
    val itemId: String,
    val questionId: String,
    val key: String,
    val kind: QuestionKind,
    val prompt: String,
    val options: List<String>,
    val mine: HistoryAnswer,
    val theirs: HistoryAnswer,
)

/** One past couple day with the questions both of us answered. */
data class HistoryDay(
    val setId: String,
    val day: LocalDate,
    val items: List<HistoryItem>,
)
