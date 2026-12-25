package com.hypergrapher.flove.core.model

/** The feed types that push. Must match `private.push_types` (docs/design/02-backend.md 4.4, 05-feed.md). */
object PushTypes {
    const val PAIRED = "paired"
    const val QUESTION_ANSWERED = "question_answered"
    const val QUESTIONS_COMPLETED = "questions_completed"
    const val THREAD_MESSAGE = "thread_message"
    const val NEW_DAY = "new_day"
    const val PREMIUM_CHANGED = "premium_changed"
    const val MOOD_SET = "mood_set"
    const val DAY_RATED = "day_rated"
    const val APPRECIATION_SENT = "appreciation_sent"
    const val NUDGE_SENT = "nudge_sent"
    const val FEELING_ASKED = "feeling_asked"
    const val STREAK_MILESTONE = "streak_milestone"

    const val MEMORY_CREATED = "memory_created"
    const val MEMORY_SIDE_ADDED = "memory_side_added"
    const val MEMORY_SIDE_ASKED = "memory_side_asked"

    const val LETTER_SEALED = "letter_sealed"
    const val LETTER_DELIVERED = "letter_delivered"
    const val EVENT_CREATED = "event_created"
    const val EVENT_UPDATED = "event_updated"
    const val EVENT_REMINDER = "event_reminder"

    const val GAME_TURN = "game_turn"
    const val GAME_FINISHED = "game_finished"
    const val GAME_NUDGE = "game_nudge"
    const val CHECKIN_DONE = "checkin_done"
    const val DATE_IDEA_MATCH = "date_idea_match"
    const val LOCATION_CONSENT_CHANGED = "location_consent_changed"
    const val PLACE_ARRIVE = "place_arrive"
    const val PLACE_LEAVE = "place_leave"
    const val TRIP_STARTED = "trip_started"
    const val TRIP_NEAR = "trip_near"
    const val TRIP_ARRIVED = "trip_arrived"
    const val SONG_SHARED = "song_shared"
    const val OUR_SONG_SET = "our_song_set"
    const val ROUND_SENT = "round_sent"
    const val ROUND_GUESSED = "round_guessed"
    const val ROUND_JUDGED = "round_judged"
    const val WHO_STARTED = "who_started"
    const val WHO_ANSWERED = "who_answered"
    const val LISTEN_INVITE = "listen_invite"
    const val LISTEN_JOINED = "listen_joined"

    /** Sent by the server's ritual reminder job (not a feed type, so no switch: its time is the setting). */
    const val RITUAL_REMINDER = "ritual_reminder"

    /** Types the Settings screen switches, in the order it shows them. The ritual reminder has its own time setting. */
    val switchable: List<String> =
        listOf(
            QUESTION_ANSWERED,
            QUESTIONS_COMPLETED,
            THREAD_MESSAGE,
            NEW_DAY,
            PAIRED,
            PREMIUM_CHANGED,
            MOOD_SET,
            DAY_RATED,
            APPRECIATION_SENT,
            NUDGE_SENT,
            FEELING_ASKED,
            STREAK_MILESTONE,
            MEMORY_CREATED,
            MEMORY_SIDE_ADDED,
            MEMORY_SIDE_ASKED,
            LETTER_SEALED,
            LETTER_DELIVERED,
            GAME_TURN,
            GAME_FINISHED,
            GAME_NUDGE,
            CHECKIN_DONE,
            DATE_IDEA_MATCH,
            LOCATION_CONSENT_CHANGED,
            PLACE_ARRIVE,
            PLACE_LEAVE,
            TRIP_STARTED,
            TRIP_NEAR,
            TRIP_ARRIVED,
            SONG_SHARED,
            OUR_SONG_SET,
            LISTEN_INVITE,
            LISTEN_JOINED,
            ROUND_SENT,
            ROUND_GUESSED,
            ROUND_JUDGED,
            WHO_STARTED,
            WHO_ANSWERED,
        )
}

/**
 * The notification preferences of the signed-in account. A missing type is on. Quiet hours are minutes after
 * midnight in the account's own time zone, and both or neither are set.
 */
data class NotificationPrefs(
    val types: Map<String, Boolean> = emptyMap(),
    val quietStart: Int? = null,
    val quietEnd: Int? = null,
    val ritualReminder: Int? = null,
) {
    fun isOn(type: String): Boolean = types[type] ?: true

    val quietHoursOn: Boolean get() = quietStart != null && quietEnd != null

    fun withType(
        type: String,
        on: Boolean,
    ): NotificationPrefs = copy(types = types + (type to on))
}

/** Where a notification or a deep link leads (`flove://open/{target}[/{id}]`, docs/design/09-notifications.md). */
sealed interface OpenTarget {
    data object Home : OpenTarget

    data object Questions : OpenTarget

    /** One daily question (its item id), with its thread. */
    data class Question(
        val itemId: String,
    ) : OpenTarget

    data object Premium : OpenTarget

    /** Tonight's ritual: my rating, the partner's once revealed. */
    data object Tonight : OpenTarget

    /** Home with the feeling sheet open ("how are you feeling?"). */
    data object Feeling : OpenTarget

    /** The Us tab: the shared streak, the jar and the rest of the couple's space (M10). */
    data object Us : OpenTarget

    /** One memory (its id), from the Memories tab or a memory's feed row or push (M11). */
    data class Memory(
        val memoryId: String,
    ) : OpenTarget

    /** The Open When letters: For you and From you (M12). */
    data object Letters : OpenTarget

    /** One letter (its id), from a push, a feed row or the letter list (M12). */
    data class Letter(
        val letterId: String,
    ) : OpenTarget

    /** The shared calendar (M13). */
    data object Calendar : OpenTarget

    /**
     * One event (its id), from a push, a feed row or the calendar (M13). [occurrence] is the day of a repeating event
     * that is meant (`yyyy-mm-dd`), when the link names one.
     */
    data class Event(
        val eventId: String,
        val occurrence: String? = null,
    ) : OpenTarget

    /** One round of a game (M14): play, reveal or its past page. [promptId] is the card whose thread is meant. */
    data class Round(
        val roundId: String,
        val promptId: String? = null,
    ) : OpenTarget

    /** A weekly check-in (M16), this week's without an id. [cardId] is the answer whose thread is meant. */
    data class CheckIn(
        val checkInId: String? = null,
        val cardId: String? = null,
    ) : OpenTarget

    /** The date ideas and what we both want (M16). */
    data object DateIdeas : OpenTarget

    data object BucketList : OpenTarget

    /** Who shares their location, and our places (M20). */
    data object Location : OpenTarget

    /** Both of us on the map (M20). */
    data object Map : OpenTarget

    /** Our songs (M21A). */
    data object Songs : OpenTarget

    /** One song (its id), from a push or a feed row (M21A). */
    data class Song(
        val songId: String,
    ) : OpenTarget

    /** One guessing round (its id), from a push or a feed row (M21D). */
    data class Guess(
        val roundId: String,
    ) : OpenTarget

    /** One round of "Who sent it?" (its id), from a push or a feed row (M21E). */
    data class Who(
        val roundId: String,
    ) : OpenTarget

    /** "Listen together": the invitation, or the song we hear (M21G). */
    data object Listen : OpenTarget

    /** Settings (M17). */
    data object Settings : OpenTarget

    /** The Explore tab (M14). */
    data object Explore : OpenTarget
}

object OpenLinks {
    const val SCHEME = "flove"
    private const val PREFIX = "flove://open/"

    /** Builds the link the server writes into a push: `flove://open/question/{id}` and so on. */
    @Suppress("CyclomaticComplexMethod") // a table: one line per link
    fun parse(link: String?): OpenTarget? {
        if (link.isNullOrBlank() || !link.startsWith(PREFIX)) return null
        val parts = link.removePrefix(PREFIX).split('/').filter { it.isNotBlank() }
        return when (parts.firstOrNull()) {
            "home" -> OpenTarget.Home
            "questions" -> OpenTarget.Questions
            "question" -> parts.getOrNull(1)?.let(OpenTarget::Question) ?: OpenTarget.Questions
            "premium" -> OpenTarget.Premium
            "tonight" -> OpenTarget.Tonight
            "feeling" -> OpenTarget.Feeling
            "us" -> OpenTarget.Us
            "memory" -> parts.getOrNull(1)?.let(OpenTarget::Memory)
            "letters" -> OpenTarget.Letters
            "letter" -> parts.getOrNull(1)?.let(OpenTarget::Letter) ?: OpenTarget.Letters
            "calendar" -> OpenTarget.Calendar
            "event" -> event(parts)
            "explore" -> OpenTarget.Explore
            "checkin" -> OpenTarget.CheckIn(parts.getOrNull(1), parts.getOrNull(2))
            "dates" -> OpenTarget.DateIdeas
            "bucket" -> OpenTarget.BucketList
            "location" -> OpenTarget.Location
            "map" -> OpenTarget.Map
            "settings" -> OpenTarget.Settings
            "songs" -> OpenTarget.Songs
            "listen" -> OpenTarget.Listen
            "guess" -> parts.getOrNull(1)?.let(OpenTarget::Guess) ?: OpenTarget.Explore
            "who" -> parts.getOrNull(1)?.let(OpenTarget::Who) ?: OpenTarget.Explore
            "song" -> parts.getOrNull(1)?.let(OpenTarget::Song) ?: OpenTarget.Songs
            "round" -> parts.getOrNull(1)?.let { OpenTarget.Round(it, parts.getOrNull(2)) } ?: OpenTarget.Explore
            else -> null
        }
    }

    /** `event/{id}`, with the day of one occurrence after it for a repeating event's reminder. */
    private fun event(parts: List<String>): OpenTarget =
        parts.getOrNull(1)?.let { OpenTarget.Event(it, parts.getOrNull(2)) } ?: OpenTarget.Calendar
}
