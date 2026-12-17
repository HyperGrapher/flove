package com.hypergrapher.flove.core.model.feed

import com.hypergrapher.flove.core.model.FeedEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Duration
import java.time.LocalDate

/** Event types the feed knows about so far (docs/design/05-feed.md §1). Later milestones add theirs here. */
object FeedTypes {
    const val PAIRED = "paired"
    const val QUESTION_ANSWERED = "question_answered"
    const val QUESTIONS_COMPLETED = "questions_completed"
    const val THREAD_MESSAGE = "thread_message"
    const val NEW_DAY = "new_day"
}

/** The 11 activity types of the filter sheet; each event type belongs to exactly one (docs/design/05-feed.md §1). */
enum class FeedCategory {
    Question, Mood, Ritual, Appreciation, Nudge, Memory, Letter, Calendar, Game, Location, Music;

    companion object {
        /**
         * Thread messages take the category of their subject ("question", "ritual", ...). Types the feed does not know
         * yet fall back to [Nudge], the neutral activity.
         */
        fun of(
            type: String,
            subjectType: String?,
        ): FeedCategory =
            when (type) {
                FeedTypes.QUESTION_ANSWERED, FeedTypes.QUESTIONS_COMPLETED, FeedTypes.NEW_DAY -> Question
                FeedTypes.THREAD_MESSAGE -> bySubject(subjectType)
                else -> Nudge
            }

        private fun bySubject(subjectType: String?): FeedCategory =
            when (subjectType) {
                "question" -> Question
                "ritual" -> Ritual
                "memory" -> Memory
                "letter" -> Letter
                "game" -> Game
                else -> Nudge
            }
    }
}

/** One question of a set that the phone's own answers cover: the set and the question key from the payload. */
data class AnsweredQuestion(val setId: String, val questionKey: String)

/**
 * What the phone knows about itself, needed for "Needs you" and unread. Built from Room; kept as plain data so the rules
 * stay pure and unit-testable.
 */
data class FeedContext(
    val me: String,
    val readEventIds: Set<String>,
    val myAnswers: Set<AnsweredQuestion>,
)

/** A feed event with its computed state. Needs you and unread are never stored (they can never go stale). */
data class FeedItem(
    val event: FeedEvent,
    val unread: Boolean,
    val needsYou: Boolean,
)

/** Rows the list shows: one event, or consecutive thread messages on one subject collapsed into one row. */
sealed interface FeedRow {
    val day: LocalDate
    val key: String

    data class Single(val item: FeedItem) : FeedRow {
        override val day: LocalDate get() = item.event.day
        override val key: String get() = item.event.id
    }

    data class ThreadRun(val subjectId: String, val items: List<FeedItem>) : FeedRow {
        override val day: LocalDate get() = items.first().event.day
        override val key: String get() = "thread:${items.first().event.id}"
    }
}

/** One couple day of rows, newest first. */
data class FeedDaySection(val day: LocalDate, val rows: List<FeedRow>)

enum class FeedChip { All, NeedsYou, Unread }

enum class FeedRange { Today, ThisWeek, ThisMonth, All }

data class FeedFilters(
    val chip: FeedChip = FeedChip.All,
    val includeMine: Boolean = false,
    val categories: Set<FeedCategory> = emptySet(),
    val range: FeedRange = FeedRange.All,
) {
    val isActive: Boolean get() = categories.isNotEmpty() || range != FeedRange.All
}

object NeedsYouRules {
    private val json = Json { ignoreUnknownKeys = true }

    /** Events the phone's own user created are never unread and never Needs you (docs/design/05-feed.md §5). */
    fun unread(
        item: FeedEvent,
        context: FeedContext,
    ): Boolean = item.actorId != context.me && item.id !in context.readEventIds

    /**
     * Needs you, per type (the "Needs you?" column of 05-feed.md §1). Only the types the feed knows yet are covered:
     * a partner's answer I have not given, and an unread thread message.
     */
    fun needsYou(
        item: FeedEvent,
        context: FeedContext,
    ): Boolean {
        if (item.actorId == context.me) return false
        return when (item.type) {
            FeedTypes.QUESTION_ANSWERED -> {
                val answered = questionOf(item) ?: return false
                answered !in context.myAnswers
            }
            FeedTypes.THREAD_MESSAGE -> unread(item, context)
            else -> false
        }
    }

    /** The set and question key an answer event points at, or null when the payload does not hold them. */
    fun questionOf(item: FeedEvent): AnsweredQuestion? =
        runCatching {
            val payload = json.parseToJsonElement(item.payloadJson).jsonObject
            val setId = payload["set_id"]?.jsonPrimitive?.content ?: return null
            val key = payload["question_key"]?.jsonPrimitive?.content ?: return null
            AnsweredQuestion(setId, key)
        }.getOrNull()
}

/** Turns the raw events into the feed's state: unread, Needs you, rows grouped by couple day. */
object FeedBuilder {
    /** Consecutive thread messages on one subject, at most this far apart, collapse into one row (05-feed.md §4). */
    val THREAD_COLLAPSE_GAP: Duration = Duration.ofMinutes(30)

    fun items(
        events: List<FeedEvent>,
        context: FeedContext,
    ): List<FeedItem> =
        events.map { event ->
            FeedItem(
                event = event,
                unread = NeedsYouRules.unread(event, context),
                needsYou = NeedsYouRules.needsYou(event, context),
            )
        }

    /** Newest first in, newest first out. Thread messages collapse only within one day. */
    fun rows(items: List<FeedItem>): List<FeedRow> {
        val rows = mutableListOf<FeedRow>()
        var run: MutableList<FeedItem>? = null
        for (item in items) {
            val current = run
            val last = current?.lastOrNull()
            if (current != null && last != null && joins(last, item)) {
                current.add(item)
                continue
            }
            run?.let { rows.add(toRow(it)) }
            if (item.event.type == FeedTypes.THREAD_MESSAGE) {
                run = mutableListOf(item)
            } else {
                run = null
                rows.add(FeedRow.Single(item))
            }
        }
        run?.let { rows.add(toRow(it)) }
        return rows
    }

    /** [next] is older than [last] (newest first); they join when both are thread messages of one subject and day. */
    private fun joins(
        last: FeedItem,
        next: FeedItem,
    ): Boolean =
        next.event.type == FeedTypes.THREAD_MESSAGE && last.event.type == FeedTypes.THREAD_MESSAGE &&
            next.event.subjectId == last.event.subjectId && next.event.day == last.event.day &&
            Duration.between(next.event.createdAt, last.event.createdAt).abs() <= THREAD_COLLAPSE_GAP

    private fun toRow(run: List<FeedItem>): FeedRow =
        if (run.size == 1) {
            FeedRow.Single(run.first())
        } else {
            FeedRow.ThreadRun(run.first().event.subjectId ?: "", run)
        }

    fun days(rows: List<FeedRow>): List<FeedDaySection> =
        rows.fold(mutableListOf<FeedDaySection>()) { sections, row ->
            val last = sections.lastOrNull()
            if (last != null && last.day == row.day) {
                sections[sections.lastIndex] = last.copy(rows = last.rows + row)
            } else {
                sections.add(FeedDaySection(row.day, listOf(row)))
            }
            sections
        }

    /** Applies the chip, "Include mine", categories and time range. [today] is the couple's today. */
    fun filter(
        items: List<FeedItem>,
        filters: FeedFilters,
        context: FeedContext,
        today: LocalDate,
    ): List<FeedItem> =
        items.filter { item ->
            val event = item.event
            val mine = event.actorId == context.me
            (filters.includeMine || !mine) &&
                when (filters.chip) {
                    FeedChip.All -> true
                    FeedChip.NeedsYou -> item.needsYou
                    FeedChip.Unread -> item.unread
                } &&
                (filters.categories.isEmpty() || FeedCategory.of(event.type, event.subjectType) in filters.categories) &&
                inRange(event.day, filters.range, today)
        }

    fun inRange(
        day: LocalDate,
        range: FeedRange,
        today: LocalDate,
    ): Boolean =
        when (range) {
            FeedRange.All -> true
            FeedRange.Today -> day == today
            FeedRange.ThisWeek -> !day.isBefore(today.minusDays(6))
            FeedRange.ThisMonth -> !day.isBefore(today.minusMonths(1))
        }

    /** The Needs you count for the tab badge: partners' items, regardless of filters. */
    fun needsYouCount(items: List<FeedItem>): Int = items.count { it.needsYou }

    fun unreadCount(items: List<FeedItem>): Int = items.count { it.unread }
}
