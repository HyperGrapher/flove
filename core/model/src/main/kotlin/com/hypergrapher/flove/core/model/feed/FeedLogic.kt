package com.hypergrapher.flove.core.model.feed

import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.OpenTarget
import com.hypergrapher.flove.core.model.music.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Event types the feed knows about so far (docs/design/05-feed.md §1). Later milestones add theirs here. */
object FeedTypes {
    const val PAIRED = "paired"
    const val QUESTION_ANSWERED = "question_answered"
    const val QUESTIONS_COMPLETED = "questions_completed"
    const val THREAD_MESSAGE = "thread_message"
    const val NEW_DAY = "new_day"
    const val PREMIUM_CHANGED = "premium_changed"
    const val MOOD_SET = "mood_set"
    const val DAY_RATED = "day_rated"
    const val RITUAL_COMPLETED = "ritual_completed"
    const val APPRECIATION_SENT = "appreciation_sent"
    const val APPRECIATION_HEARTED = "appreciation_hearted"
    const val NUDGE_SENT = "nudge_sent"
    const val FEELING_ASKED = "feeling_asked"
    const val MOOD_CLEARED = "mood_cleared"
    const val STREAK_MILESTONE = "streak_milestone"
    const val STREAK_FREEZE_USED = "streak_freeze_used"
    const val MEMORY_CREATED = "memory_created"
    const val MEMORY_SIDE_ADDED = "memory_side_added"
    const val MEMORY_PHOTO_ADDED = "memory_photo_added"
    const val MEMORY_SIDE_ASKED = "memory_side_asked"
    const val LETTER_SEALED = "letter_sealed"
    const val LETTER_DELIVERED = "letter_delivered"
    const val LETTER_OPENED = "letter_opened"
    const val EVENT_CREATED = "event_created"
    const val EVENT_UPDATED = "event_updated"
    const val EVENT_RESPONSE = "event_response"

    /** Changed without a feed row: the partner's calendar refetches (silent, D-182). Never shown. */
    const val EVENT_CHANGED = "event_changed"

    const val GAME_TURN = "game_turn"
    const val GAME_FINISHED = "game_finished"
    const val GAME_NUDGE = "game_nudge"
    const val GAME_REACTION = "game_reaction"
    const val GAME_EXPERIMENT_SET = "game_experiment_set"

    const val CHECKIN_DONE = "checkin_done"
    const val DATE_IDEA_MATCH = "date_idea_match"
    const val BUCKET_ITEM_ADDED = "bucket_item_added"
    const val BUCKET_ITEM_DONE = "bucket_item_done"

    /** One of us changed the start date, the day start or the time zone (M17). */
    const val COUPLE_SETTINGS_CHANGED = "couple_settings_changed"

    /** A yes or no to sharing locations (M20); a pause or a changed place is the silent `location_changed`. */
    const val LOCATION_CONSENT_CHANGED = "location_consent_changed"
    const val PLACE_ARRIVE = "place_arrive"
    const val PLACE_LEAVE = "place_leave"

    /** A trip ended because we are together; "almost there" is a push without a row. */
    const val TRIP_ARRIVED = "trip_arrived"

    const val SONG_SHARED = "song_shared"
    const val SONG_REACTED = "song_reacted"
    const val OUR_SONG_SET = "our_song_set"

    const val ROUND_SENT = "round_sent"
    const val ROUND_GUESSED = "round_guessed"
    const val ROUND_JUDGED = "round_judged"
    const val WHO_STARTED = "who_started"
    const val WHO_ANSWERED = "who_answered"
    const val LISTEN_INVITE = "listen_invite"
    const val LISTEN_JOINED = "listen_joined"

    /** Rows of a guessing round (M21D); their subject is the round. What was hummed or guessed is never in them. */
    val GUESS_EVENTS = setOf(ROUND_SENT, ROUND_GUESSED, ROUND_JUDGED)
    val WHO_EVENTS = setOf(WHO_STARTED, WHO_ANSWERED)

    /** "Listen together" (M21G). Which song it was is never in them. */
    val LISTEN_EVENTS = setOf(LISTEN_INVITE, LISTEN_JOINED)

    /** Changed without a feed row: a song edited or removed, or a Song of the moment (M21A). Never shown. */
    const val SONGS_CHANGED = "songs_changed"

    /** Every song row; their subject is the song, and a row whose song is gone is not shown (M21A). */
    val SONG_EVENTS = setOf(SONG_SHARED, SONG_REACTED, OUR_SONG_SET)

    val PLACE_EVENTS = setOf(PLACE_ARRIVE, PLACE_LEAVE)

    val LOCATION_EVENTS = PLACE_EVENTS + LOCATION_CONSENT_CHANGED + TRIP_ARRIVED

    /** Rows of the bucket list (M16); `extras_changed` is silent. */
    val BUCKET_EVENTS = setOf(BUCKET_ITEM_ADDED, BUCKET_ITEM_DONE)

    /** Every game row; their subject is the round (docs/design/05-feed.md, M14). `game_changed` is silent. */
    val GAME_EVENTS = setOf(GAME_TURN, GAME_FINISHED, GAME_NUDGE, GAME_REACTION, GAME_EXPERIMENT_SET)

    /** Every memory event; their subject is the memory, and a row whose memory is gone is not shown. */
    val MEMORY_EVENTS = setOf(MEMORY_CREATED, MEMORY_SIDE_ADDED, MEMORY_PHOTO_ADDED, MEMORY_SIDE_ASKED)

    /** Every letter event; their subject is the letter (docs/design/05-feed.md, M12). */
    val LETTER_EVENTS = setOf(LETTER_SEALED, LETTER_DELIVERED, LETTER_OPENED)

    /** Every calendar row with a feed row; their subject is the event (docs/design/05-feed.md, M13). */
    val EVENT_EVENTS = setOf(EVENT_CREATED, EVENT_UPDATED, EVENT_RESPONSE)
}

/** Activity type of a feed event: the colour and icon of its row (docs/design/05-feed.md §1). */
object FeedActivity {
    /**
     * Thread messages take the activity of their subject ("question", "ritual", ...);
     * unknown types are [ActivityType.Nudge].
     */
    fun of(
        type: String,
        subjectType: String?,
    ): ActivityType =
        when (type) {
            FeedTypes.QUESTION_ANSWERED, FeedTypes.QUESTIONS_COMPLETED, FeedTypes.NEW_DAY -> ActivityType.Question
            FeedTypes.THREAD_MESSAGE -> bySubject(subjectType)
            FeedTypes.MOOD_SET, FeedTypes.FEELING_ASKED -> ActivityType.Mood
            FeedTypes.DAY_RATED, FeedTypes.RITUAL_COMPLETED, FeedTypes.CHECKIN_DONE -> ActivityType.Ritual
            FeedTypes.APPRECIATION_SENT, FeedTypes.APPRECIATION_HEARTED -> ActivityType.Appreciation
            FeedTypes.STREAK_MILESTONE, FeedTypes.STREAK_FREEZE_USED -> ActivityType.Streak
            in FeedTypes.MEMORY_EVENTS -> ActivityType.Memory
            in FeedTypes.LETTER_EVENTS -> ActivityType.Letter
            in FeedTypes.EVENT_EVENTS -> ActivityType.Calendar
            in FeedTypes.GAME_EVENTS, FeedTypes.DATE_IDEA_MATCH -> ActivityType.Game
            in FeedTypes.BUCKET_EVENTS -> ActivityType.Memory
            in FeedTypes.LOCATION_EVENTS -> ActivityType.Location
            in FeedTypes.SONG_EVENTS, in FeedTypes.LISTEN_EVENTS -> ActivityType.Music
            in FeedTypes.GUESS_EVENTS, in FeedTypes.WHO_EVENTS -> ActivityType.Music
            else -> ActivityType.Nudge
        }

    private fun bySubject(subjectType: String?): ActivityType =
        when (subjectType) {
            "question" -> ActivityType.Question
            "ritual", "checkin" -> ActivityType.Ritual
            "memory" -> ActivityType.Memory
            "letter" -> ActivityType.Letter
            "game" -> ActivityType.Game
            else -> ActivityType.Nudge
        }
}

/** One question of a set that the phone's own answers cover: the set and the question key from the payload. */
data class AnsweredQuestion(
    val setId: String,
    val questionKey: String,
)

/**
 * What the phone knows about itself, needed for "Needs you" and unread. Built from Room;
 * kept as plain data so the rules stay pure and unit-testable.
 */
data class FeedContext(
    val me: String,
    val readEventIds: Set<String>,
    val myAnswers: Set<AnsweredQuestion>,
    /** The couple's today ([CoupleDay]); "Needs you" for partner answers ends after yesterday (review M08 H2). */
    val today: LocalDate = LocalDate.MIN,
    /**
     * Daily items the phone knows I have not answered (the item's own `mine` flag). An item that is not here is
     * unknown, and an unknown row is never Needs you.
     */
    val openItemIds: Set<String> = emptySet(),
    /** Question text by daily item id, for the row's title. */
    val titles: Map<String, String> = emptyMap(),
    /**
     * Couple days I have rated on this phone (`my_day_ratings`). A partner's `day_rated` for a day not in here is
     * Needs you; the repository keeps today and yesterday current, the window Needs you covers.
     */
    val myRatedDays: Set<LocalDate> = emptySet(),
    /** When the phone last looked: a feeling question stops being Needs you 12 hours after it was asked. */
    val now: Instant = Instant.EPOCH,
    /** When I last shared a feeling (my newest `mood_set`); a question asked before that is answered. */
    val myLastFeelingAt: Instant? = null,
    /**
     * The memories the phone has (its cached list). A memory row for a memory not in here is hidden:
     * it was deleted.
     */
    val memoryIds: Set<String> = emptySet(),
    /** The memories I have written my side of; a partner's new memory is Needs you until I have. */
    val myMemorySideIds: Set<String> = emptySet(),
    /**
     * The phone's memory list is complete (fetched, and shorter than the server's cap). A memory row for a memory that
     * is not in it is hidden only then; before the first fetch every memory row stays (review M11 L9).
     */
    val memoriesComplete: Boolean = true,
    /**
     * The letters to me that the phone has as delivered and not opened (M6). A `letter_delivered` row is Needs you
     * only while its letter is in here: before the letter list has loaded nothing is, my own open clears it at once,
     * and a letter I wrote never is.
     */
    val deliveredLetterIds: Set<String> = emptySet(),
    /**
     * The events the phone has as asked of me and not answered (D-184). An `event_created` or `event_updated` row is
     * Needs you only while its event is in here.
     */
    val awaitingEventIds: Set<String> = emptySet(),
    /** Open rounds where it is my turn; a `game_turn` row is Needs you while its round is in here (M14). */
    val gameTurnIds: Set<String> = emptySet(),
    /** Finished rounds whose reveal I have not opened; the same for `game_finished`. */
    val gameRevealIds: Set<String> = emptySet(),
    /** Check-ins that wait for me: the partner is done and I am not, or both are and I have not looked (M16). */
    val checkInIds: Set<String> = emptySet(),
    /** My partner said yes to sharing locations and I have not answered (M20); only the newest such row asks. */
    val locationAsked: Boolean = false,
    /** The songs the phone has, by id: a song row shows name and cover from here, never from the event. */
    val songs: Map<String, Song> = emptyMap(),
    /** The phone's song list is complete, so a song that is not in it was removed (like [memoriesComplete]). */
    val songsComplete: Boolean = false,
    /**
     * Guessing rounds that wait for me: to guess, to say whether the guess counts, or to play "Who sent it?"; and an
     * open invitation to listen together (M21G).
     */
    val guessIds: Set<String> = emptySet(),
    /** Every guessing round the phone knows; null while that isn't the whole list. */
    val roundIds: Set<String>? = null,
)

/** A feed event with its computed state. Needs you and unread are never stored (they can never go stale). */
data class FeedItem(
    val event: FeedEvent,
    val unread: Boolean,
    val needsYou: Boolean,
    /** The question's text for answer and thread rows, when the phone has it. */
    val title: String? = null,
    /** The answer of an `event_response` row (yes, maybe or no), carried in its payload. */
    val answer: String? = null,
    /** An appreciation's text, carried in the event payload (review M09 M4). */
    val body: String? = null,
    /** An appreciation that was hearted (an `appreciation_hearted` event for the same subject exists). */
    val hearted: Boolean = false,
    /** The mood key of a `mood_set` event (`miss_you`), so the row can name it. */
    val mood: String? = null,
    /** A calendar row about an event its actor added for themselves only (D-206). */
    val justMe: Boolean = false,
    /** The song of a song row, once the phone has it. */
    val song: Song? = null,
)

/** Rows the list shows: one event, or consecutive thread messages on one subject collapsed into one row. */
sealed interface FeedRow {
    val day: LocalDate
    val key: String

    /** The first (newest) item: the row's time, actor and type. */
    val first: FeedItem

    /** Every event the row stands for, so opening it can mark them all read. */
    val eventIds: List<String>

    data class Single(
        val item: FeedItem,
    ) : FeedRow {
        override val day: LocalDate get() = item.event.day
        override val key: String get() = item.event.id
        override val first: FeedItem get() = item
        override val eventIds: List<String> get() = listOf(item.event.id)
    }

    data class ThreadRun(
        val subjectId: String,
        val items: List<FeedItem>,
    ) : FeedRow {
        override val day: LocalDate get() = items.first().event.day
        override val key: String get() = "thread:${items.first().event.id}"
        override val first: FeedItem get() = items.first()
        override val eventIds: List<String> get() = items.map { it.event.id }
    }
}

/**
 * Where opening a row leads (the same targets as a notification tap). Answers and their threads open the question;
 * completed questions open the list; the other types have no screen of their own yet, so they open Home.
 */
object FeedTargets {
    /** Where a letter's row or push goes; null for the other event types. */
    private fun letterTarget(event: FeedEvent): OpenTarget? {
        val subject = event.subjectId
        return when {
            event.type == FeedTypes.LETTER_SEALED || event.type == FeedTypes.LETTER_OPENED -> {
                OpenTarget.Letters
            }

            event.type == FeedTypes.LETTER_DELIVERED && subject != null -> {
                OpenTarget.Letter(subject)
            }

            event.type == FeedTypes.THREAD_MESSAGE && event.subjectType == "letter" && subject != null -> {
                OpenTarget.Letter(subject)
            }

            else -> {
                null
            }
        }
    }

    /** A game row opens its round; a message under a card opens the round at that card. */
    private fun gameTarget(event: FeedEvent): OpenTarget? {
        val subject = event.subjectId ?: return null
        return when {
            event.type in FeedTypes.GAME_EVENTS -> {
                OpenTarget.Round(subject)
            }

            event.type == FeedTypes.THREAD_MESSAGE && event.subjectType == "game" -> {
                NeedsYouRules.payloadField(event, "round_id")?.let { OpenTarget.Round(it, subject) }
            }

            else -> {
                null
            }
        }
    }

    /** The extras' rows (M16); a message under a check-in answer opens the check-in at it. */
    private fun extrasTarget(event: FeedEvent): OpenTarget? =
        when {
            event.type == FeedTypes.CHECKIN_DONE -> {
                OpenTarget.CheckIn(event.subjectId)
            }

            event.type == FeedTypes.DATE_IDEA_MATCH -> {
                OpenTarget.DateIdeas
            }

            event.type in FeedTypes.BUCKET_EVENTS -> {
                OpenTarget.BucketList
            }

            event.type == FeedTypes.THREAD_MESSAGE && event.subjectType == "checkin" -> {
                OpenTarget.CheckIn(NeedsYouRules.payloadField(event, "checkin_id"), event.subjectId)
            }

            else -> {
                null
            }
        }

    private val usTargets =
        mapOf(
            FeedTypes.COUPLE_SETTINGS_CHANGED to OpenTarget.Settings,
            FeedTypes.STREAK_MILESTONE to OpenTarget.Us,
            FeedTypes.STREAK_FREEZE_USED to OpenTarget.Us,
            FeedTypes.LOCATION_CONSENT_CHANGED to OpenTarget.Location,
            FeedTypes.PLACE_ARRIVE to OpenTarget.Map,
            FeedTypes.PLACE_LEAVE to OpenTarget.Map,
            FeedTypes.TRIP_ARRIVED to OpenTarget.Map,
        )

    /** The page of the memory, date or song a row is about. */
    private fun thing(
        type: String,
        id: String,
    ): OpenTarget? =
        when (type) {
            in FeedTypes.MEMORY_EVENTS -> OpenTarget.Memory(id)
            in FeedTypes.EVENT_EVENTS -> OpenTarget.Event(id)
            in FeedTypes.SONG_EVENTS -> OpenTarget.Song(id)
            in FeedTypes.GUESS_EVENTS -> OpenTarget.Guess(id)
            in FeedTypes.WHO_EVENTS -> OpenTarget.Who(id)
            in FeedTypes.LISTEN_EVENTS -> OpenTarget.Listen
            else -> null
        }

    fun of(event: FeedEvent): OpenTarget {
        val subject = event.subjectId
        val aboutQuestion =
            event.type == FeedTypes.QUESTION_ANSWERED ||
                (event.type == FeedTypes.THREAD_MESSAGE && event.subjectType == "question")
        return letterTarget(event) ?: gameTarget(event) ?: extrasTarget(event) ?: when {
            aboutQuestion && subject != null -> {
                OpenTarget.Question(subject)
            }

            event.type == FeedTypes.QUESTIONS_COMPLETED -> {
                OpenTarget.Questions
            }

            event.type == FeedTypes.DAY_RATED || event.type == FeedTypes.RITUAL_COMPLETED -> {
                OpenTarget.Tonight
            }

            event.type == FeedTypes.FEELING_ASKED -> {
                OpenTarget.Feeling
            }

            event.type in usTargets -> {
                usTargets.getValue(event.type)
            }

            else -> {
                subject?.let { thing(event.type, it) } ?: OpenTarget.Home
            }
        }
    }
}

/** One couple day of rows, newest first. */
data class FeedDaySection(
    val day: LocalDate,
    val rows: List<FeedRow>,
)

@Serializable
enum class FeedChip { All, NeedsYou, Unread }

@Serializable
enum class FeedRange { Today, ThisWeek, ThisMonth, All }

@Serializable
data class FeedFilters(
    val chip: FeedChip = FeedChip.All,
    val includeMine: Boolean = false,
    val activities: Set<ActivityType> = emptySet(),
    val range: FeedRange = FeedRange.All,
) {
    /**
     * Activities or a time range narrow the list (the sheet's dot). The chips are not counted:
     * they are the list's own tabs.
     */
    val isActive: Boolean get() = activities.isNotEmpty() || range != FeedRange.All

    /** The sheet's "Clear": back to everything, keeping the chip and "Include mine". */
    fun cleared(): FeedFilters = copy(activities = emptySet(), range = FeedRange.All)
}

/** Reads the few payload fields the feed rows show (the server writes them; older events may lack them). */
object FeedPayloads {
    private val json = Json { ignoreUnknownKeys = true }

    /** The streak length of a `streak_milestone` payload, or null for events without one. */
    fun daysOf(item: FeedEvent): Int? =
        runCatching {
            json
                .parseToJsonElement(item.payloadJson)
                .jsonObject["days"]
                ?.jsonPrimitive
                ?.content
                ?.toInt()
        }.getOrNull()
}

/** Filters are stored per user as JSON; a missing or damaged value reads as the defaults. */
object FeedFilterCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(filters: FeedFilters): String = json.encodeToString(FeedFilters.serializer(), filters)

    fun decode(stored: String?): FeedFilters =
        stored?.let { runCatching { json.decodeFromString(FeedFilters.serializer(), it) }.getOrNull() } ?: FeedFilters()
}

object NeedsYouRules {
    private val json = Json { ignoreUnknownKeys = true }

    /** Events the phone's own user created are never unread and never Needs you (docs/design/05-feed.md §5). */
    fun unread(
        item: FeedEvent,
        context: FeedContext,
    ): Boolean = !item.silent && item.actorId != context.me && item.id !in context.readEventIds

    /** The server refuses answers older than yesterday (`FLOVE:EXPIRED`), so Needs you ends there too (H2). */
    fun withinAnswerWindow(
        day: LocalDate,
        today: LocalDate,
    ): Boolean = !day.isBefore(today.minusDays(1))

    /**
     * Needs you, per type (the "Needs you?" column of 05-feed.md §1). Only the types the feed knows yet are covered:
     * a partner's answer I have not given, and an unread thread message.
     */
    @Suppress("CyclomaticComplexMethod") // a table: one line per type
    fun needsYou(
        item: FeedEvent,
        context: FeedContext,
    ): Boolean {
        if (item.actorId == context.me || item.silent) return false
        return when (item.type) {
            FeedTypes.QUESTION_ANSWERED -> {
                val answered = questionOf(item) ?: return false
                withinAnswerWindow(item.day, context.today) &&
                    item.subjectId in context.openItemIds &&
                    answered !in context.myAnswers
            }

            FeedTypes.THREAD_MESSAGE -> {
                unread(item, context)
            }

            FeedTypes.DAY_RATED -> {
                withinAnswerWindow(item.day, context.today) && item.day !in context.myRatedDays
            }

            FeedTypes.FEELING_ASKED -> {
                feelingNeedsYou(item, context)
            }

            FeedTypes.MEMORY_CREATED, FeedTypes.MEMORY_SIDE_ASKED -> {
                // until I have written my side of it (docs/design/05-feed.md §1)
                item.subjectId != null && item.subjectId !in context.myMemorySideIds
            }

            FeedTypes.LETTER_DELIVERED -> {
                // until I have opened it, and only for a letter the phone knows is delivered to me (05-feed.md §1, M12)
                item.subjectId != null && item.subjectId in context.deliveredLetterIds
            }

            FeedTypes.EVENT_CREATED, FeedTypes.EVENT_UPDATED -> {
                // until I have answered it, while it starts no more than a day ago (05-feed.md §1, D-184)
                item.subjectId != null && item.subjectId in context.awaitingEventIds
            }

            FeedTypes.GAME_TURN -> {
                item.subjectId in context.gameTurnIds
            }

            FeedTypes.GAME_FINISHED -> {
                item.subjectId in context.gameRevealIds
            }

            FeedTypes.ROUND_SENT, FeedTypes.ROUND_GUESSED, FeedTypes.WHO_STARTED, FeedTypes.LISTEN_INVITE -> {
                item.subjectId in context.guessIds
            }

            FeedTypes.CHECKIN_DONE -> {
                item.subjectId in context.checkInIds
            }

            FeedTypes.LOCATION_CONSENT_CHANGED -> {
                context.locationAsked && payloadField(item, "on") == "true"
            }

            else -> {
                false
            }
        }
    }

    /** A "how are you feeling?" question is Needs you for 12 hours, and until I share a feeling after it was asked. */
    private fun feelingNeedsYou(
        item: FeedEvent,
        context: FeedContext,
    ): Boolean =
        Duration.between(item.createdAt, context.now) < FEELING_ASK_WINDOW &&
            (context.myLastFeelingAt?.isBefore(item.createdAt) ?: true)

    /** How long a "how are you feeling?" question stays Needs you. */
    val FEELING_ASK_WINDOW: Duration = Duration.ofHours(12)

    /** A text field of the event's payload (a calendar row's title, an answer's status), or null. */
    fun payloadField(
        item: FeedEvent,
        name: String,
    ): String? =
        runCatching {
            json
                .parseToJsonElement(item.payloadJson)
                .jsonObject[name]
                ?.jsonPrimitive
                ?.content
        }.getOrNull()?.takeIf { it.isNotBlank() }

    /** The mood key in a `mood_set` payload. */
    fun moodOf(item: FeedEvent): String? =
        runCatching {
            json
                .parseToJsonElement(item.payloadJson)
                .jsonObject["mood"]
                ?.jsonPrimitive
                ?.content
        }.getOrNull()?.takeIf { it.isNotBlank() }

    /** The text of an appreciation event, or null for events from before the text was added. */
    fun bodyOf(item: FeedEvent): String? =
        runCatching {
            json
                .parseToJsonElement(item.payloadJson)
                .jsonObject["body"]
                ?.jsonPrimitive
                ?.content
        }.getOrNull()?.takeIf { it.isNotBlank() }

    /** The set and question key an answer event points at, or null when the payload does not hold them. */
    fun questionOf(item: FeedEvent): AnsweredQuestion? =
        runCatching {
            val payload = json.parseToJsonElement(item.payloadJson).jsonObject
            val setId = payload["set_id"]?.jsonPrimitive?.content ?: return null
            val key = payload["question_key"]?.jsonPrimitive?.content ?: return null
            AnsweredQuestion(setId, key)
        }.getOrNull()
}

/** A memory event for a memory the phone no longer has (deleted by its creator): it is not shown. */
private fun isDeletedMemory(
    event: FeedEvent,
    context: FeedContext,
): Boolean = context.memoriesComplete && event.type in FeedTypes.MEMORY_EVENTS && event.subjectId !in context.memoryIds

/** A song row for a song that its sharer removed. */
private fun isRemovedSong(
    event: FeedEvent,
    context: FeedContext,
): Boolean = context.songsComplete && event.type in FeedTypes.SONG_EVENTS && event.subjectId !in context.songs

/** A guessing round that its sender took back. */
private fun isTakenBack(
    event: FeedEvent,
    context: FeedContext,
): Boolean = event.type in FeedTypes.GUESS_EVENTS && context.roundIds?.let { event.subjectId !in it } == true

private fun isGone(
    event: FeedEvent,
    context: FeedContext,
): Boolean = isDeletedMemory(event, context) || isRemovedSong(event, context) || isTakenBack(event, context)

private fun songOf(
    event: FeedEvent,
    context: FeedContext,
): Song? = if (event.type in FeedTypes.SONG_EVENTS) context.songs[event.subjectId] else null

/** Where I arrived is news for the one who chose the place, and private to them: my own phone never lists it. */
private fun isAboutMe(
    event: FeedEvent,
    context: FeedContext,
): Boolean = event.type in FeedTypes.PLACE_EVENTS && event.actorId == context.me

/** Turns the raw events into the feed's state: unread, Needs you, rows grouped by couple day. */
object FeedBuilder {
    /** Consecutive thread messages on one subject, at most this far apart, collapse into one row (05-feed.md §4). */
    val THREAD_COLLAPSE_GAP: Duration = Duration.ofMinutes(30)

    /** "This week" is today and the six days before it. */
    private const val WEEK_LOOKBACK_DAYS = 6L

    fun items(
        events: List<FeedEvent>,
        context: FeedContext,
    ): List<FeedItem> {
        val lastFeeling =
            events
                .filter { it.type == FeedTypes.MOOD_SET && it.actorId == context.me }
                .maxOfOrNull { it.createdAt }
        val ctx = context.copy(myLastFeelingAt = lastFeeling)
        val hearted =
            events.filter { it.type == FeedTypes.APPRECIATION_HEARTED }.mapNotNullTo(
                mutableSetOf(),
            ) { it.subjectId }
        // One "Needs you" row per event: the newest of its planned and changed rows asks (review M13 L6).
        val askingEventRows =
            events
                .filter { it.type == FeedTypes.EVENT_CREATED || it.type == FeedTypes.EVENT_UPDATED }
                .filter { NeedsYouRules.needsYou(it, ctx) }
                .groupBy { it.subjectId }
                .values
                .map { rows -> rows.maxBy { it.createdAt }.id }
                .toSet()
        // asked twice is still one question
        val askingLocationRow =
            events
                .filter { it.type == FeedTypes.LOCATION_CONSENT_CHANGED && it.actorId != ctx.me }
                .maxByOrNull { it.createdAt }
                ?.id
        return events
            .filterNot { it.silent || isGone(it, ctx) || isAboutMe(it, ctx) }
            .map { event ->
                FeedItem(
                    event = event,
                    unread = NeedsYouRules.unread(event, ctx),
                    needsYou =
                        NeedsYouRules.needsYou(event, ctx) &&
                            (
                                (event.type != FeedTypes.EVENT_CREATED && event.type != FeedTypes.EVENT_UPDATED) ||
                                    event.id in askingEventRows
                            ) &&
                            (event.type != FeedTypes.LOCATION_CONSENT_CHANGED || event.id == askingLocationRow),
                    title =
                        event.subjectId?.let { ctx.titles[it] }
                            ?: event.takeIf(::carriesTitle)?.let { NeedsYouRules.payloadField(it, "title") },
                    body = if (event.type == FeedTypes.APPRECIATION_SENT) NeedsYouRules.bodyOf(event) else null,
                    song = songOf(event, ctx),
                    hearted = event.type == FeedTypes.APPRECIATION_SENT && event.subjectId in hearted,
                    mood = if (event.type == FeedTypes.MOOD_SET) NeedsYouRules.moodOf(event) else null,
                    justMe =
                        event.type in FeedTypes.EVENT_EVENTS &&
                            NeedsYouRules.payloadField(event, "just_me") == "true",
                    answer =
                        if (event.type ==
                            FeedTypes.EVENT_RESPONSE
                        ) {
                            NeedsYouRules.payloadField(event, "status")
                        } else {
                            null
                        },
                )
            }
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

    /**
     * The couple day of the list item at [index]. The list holds, per section, one day divider followed by its rows, so
     * a section takes `1 + rows.size` items. Past the end it is the last day; null when the list is empty.
     */
    fun dayAtListIndex(
        sections: List<FeedDaySection>,
        index: Int,
    ): LocalDate? {
        var start = 0
        for (section in sections) {
            val count = 1 + section.rows.size
            if (index < start + count) return section.day
            start += count
        }
        return sections.lastOrNull()?.day
    }

    /** Applies the chip, "Include mine", activities and time range. [today] is the couple's today. */
    fun filter(
        items: List<FeedItem>,
        filters: FeedFilters,
        me: String,
        today: LocalDate,
    ): List<FeedItem> =
        items.filter { item ->
            val event = item.event
            val mine = event.actorId == me
            (filters.includeMine || !mine || event.type == FeedTypes.QUESTIONS_COMPLETED) &&
                when (filters.chip) {
                    FeedChip.All -> true
                    FeedChip.NeedsYou -> item.needsYou
                    FeedChip.Unread -> item.unread
                } &&
                (
                    filters.activities.isEmpty() || FeedActivity.of(
                        event.type,
                        event.subjectType,
                    ) in filters.activities
                ) &&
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
            FeedRange.ThisWeek -> !day.isBefore(today.minusDays(WEEK_LOOKBACK_DAYS))
            FeedRange.ThisMonth -> !day.isBefore(today.minusMonths(1))
        }

    /** The Needs you count for the tab badge: partners' items, regardless of filters. */
    fun needsYouCount(items: List<FeedItem>): Int = items.count { it.needsYou }

    fun unreadCount(items: List<FeedItem>): Int = items.count { it.unread }
}

/** Rows whose title came with them; every other row looks its title up. */
private fun carriesTitle(event: FeedEvent): Boolean =
    event.type in TITLED || event.subjectType == "game" || event.subjectType == "checkin"

private val TITLED =
    FeedTypes.EVENT_EVENTS + FeedTypes.GAME_EVENTS + FeedTypes.BUCKET_EVENTS + FeedTypes.PLACE_EVENTS +
        FeedTypes.DATE_IDEA_MATCH
