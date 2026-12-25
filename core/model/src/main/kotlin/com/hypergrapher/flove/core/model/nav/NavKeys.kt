package com.hypergrapher.flove.core.model.nav

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The five tab roots. Cross-feature navigation goes through keys defined here and wired in `app`. */
@Serializable
data object HomeKey : NavKey

@Serializable
data object ExploreKey : NavKey

@Serializable
data object FeedKey : NavKey

@Serializable
data object MemoriesKey : NavKey

@Serializable
data object UsKey : NavKey

/** Tab order in the tab bar. Home is first and is where Back goes from any other tab. */
val TopLevelKeys: List<NavKey> = listOf(HomeKey, ExploreKey, FeedKey, MemoriesKey, UsKey)

/** Today's four questions (pushed on top of Home). */
@Serializable
data object QuestionsKey : NavKey

/** The reveal of one question: both answers and the thread. [itemId] is the daily set item. */
@Serializable
data class RevealKey(
    val itemId: String,
) : NavKey

/** The Premium screen. [highlight] names the feature that sent the user here (see `PremiumFeature`), or null. */
@Serializable
data class PremiumKey(
    val highlight: String? = null,
) : NavKey

/** Past days of questions with both answers (premium). Pushed from the Questions top bar. */
@Serializable
data object QuestionHistoryKey : NavKey

/** The Jar of appreciations, pushed on top of the Us tab (M10). */
@Serializable
data object JarKey : NavKey

/** Settings (M17), from the Us tab, or from pairing for a person without a partner. */
@Serializable
data object SettingsKey : NavKey

@Serializable
data object NotificationSettingsKey : NavKey

/** The home-screen widgets (M18): what there is, what is placed, and its style. */
@Serializable
data object WidgetsKey : NavKey

/** My photo, name and birthday. */
@Serializable
data object ProfileEditKey : NavKey

/** The start date, when the day starts, and the time zone: the same for both. */
@Serializable
data object CoupleSettingsKey : NavKey

/** Birthdays and the anniversary that were hidden from the calendar. */
@Serializable
data object HiddenEventsKey : NavKey

@Serializable
data object ExportKey : NavKey

@Serializable
data object UnpairKey : NavKey

@Serializable
data object DeleteAccountKey : NavKey

/** Privacy and terms (placeholders until M23). */
@Serializable
data object LegalKey : NavKey

@Serializable
data object LicencesKey : NavKey

/** Tonight's ritual: mood, day rating and one line (M09). Opened from Home, the Needs-you rows and notifications. */
@Serializable
data object TonightKey : NavKey

/** One memory's detail (M11). */
@Serializable
data class MemoryKey(
    val memoryId: String,
) : NavKey

/** The memory editor: a new memory (optionally with a title from a question, M11) or the memory being edited. */
@Serializable
data class MemoryEditorKey(
    val memoryId: String? = null,
    val prefillTitle: String? = null,
) : NavKey

/** The Open When letters: For you and From you, pushed on top of the Us tab (M12). */
@Serializable
data object LettersKey : NavKey

/** One letter (M12): its title while sealed, the text once it is delivered or opened. */
@Serializable
data class LetterKey(
    val letterId: String,
) : NavKey

/**
 * The Writer (M12): a new letter for the occasion [occasion] (a `LetterOccasion` key), or the draft [letterId] being
 * finished.
 */
@Serializable
data class LetterWriterKey(
    val occasion: String? = null,
    val letterId: String? = null,
) : NavKey

/** The shared calendar (M13): the countdown, the month and the day's events, pushed from Home or the Us tab. */
@Serializable
data object CalendarKey : NavKey

/**
 * One event (M13): its details and the answers, from the calendar, the feed or a push. [occurrence] is the day shown of
 * a repeating event (`yyyy-mm-dd`); without one the detail shows the next occurrence.
 */
@Serializable
data class EventKey(
    val eventId: String,
    val occurrence: String? = null,
) : NavKey

/**
 * The event editor (M13): a new event, optionally preset (Reveal's "Make it a date" presets a date that is "together"),
 * or the event [eventId] being edited.
 */
@Serializable
data class EventEditorKey(
    val eventId: String? = null,
    val presetKind: String? = null,
    val presetTogether: Boolean = false,
    val presetNotes: String? = null,
    val presetTitle: String? = null,
) : NavKey

/** One game type (M14): how a round goes, its decks and our rounds. [type] is a `GameType` key. */
@Serializable
data class GameTypeKey(
    val type: String,
) : NavKey

/**
 * A round (M14): play, waiting, reveal and results, or its past page once I have seen the reveal. [promptId] opens the
 * thread of that card.
 */
@Serializable
data class RoundKey(
    val roundId: String,
    val promptId: String? = null,
) : NavKey

/** Before a round starts (M14): the type's steps, the depth and "in your own time" or "together now". */
@Serializable
data class RoundIntroKey(
    val deck: String,
    val live: Boolean = false,
) : NavKey

/** Our games (M14): open rounds, then the finished ones by month. [type] preselects a filter. */
@Serializable
data class GameHistoryKey(
    val type: String? = null,
) : NavKey

/** A weekly check-in (M16): this week's without an id. [cardId] opens the thread under that answer. */
@Serializable
data class CheckInKey(
    val checkInId: String? = null,
    val cardId: String? = null,
) : NavKey

/** Date ideas to swipe (M16); with [matches] at what we both want. */
@Serializable
data class DateIdeasKey(
    val matches: Boolean = false,
) : NavKey

/** What fills your cup (M16): the seven ways, or both cups once I have taken it. */
@Serializable
data object CupKey : NavKey

@Serializable
data object BucketListKey : NavKey

/** The repair guide (M16); nothing on it is stored. */
@Serializable
data object RepairGuideKey : NavKey

/** What we've learned (M15): the love map, shared strengths, the experiment and the wishes we share. */
@Serializable
data object GameLearnedKey : NavKey

/** The full-screen photo viewer of a memory, starting at [index]. */
@Serializable
data class MemoryPhotosKey(
    val memoryId: String,
    val index: Int,
) : NavKey

/** Who shares their location, how, and our places (M20). */
@Serializable
data object LocationKey : NavKey

/** Both of us on the map (M20), once we both said yes. */
@Serializable
data object LocationMapKey : NavKey

/** A new place, or the place [placeId] being edited (M20). */
@Serializable
data class PlaceEditorKey(
    val placeId: String? = null,
) : NavKey

/** Settings, Music: Spotify as the player (M21B). */
@Serializable
data object MusicSettingsKey : NavKey

/** Settings, Music, "Your Spotify" (M21F): what the connected account is used for. */
@Serializable
data object YourSpotifyKey : NavKey

/** Songs we both play (M21F). */
@Serializable
data object CommonSongsKey : NavKey

/** Our songs (M21A): everything we shared, by month. */
@Serializable
data object SongsKey : NavKey

/** One song's page (M21A). */
@Serializable
data class SongKey(
    val songId: String,
) : NavKey

/**
 * The share sheet (M21A). [text] is what a music app shared, or null to pick a song; [subject] is the name some apps
 * send along; with [moment] the song goes to Song of the moment unless I choose otherwise.
 */
@Serializable
data class ShareSongKey(
    val text: String? = null,
    val subject: String? = null,
    val moment: Boolean = false,
) : NavKey

/** Hum it (M21D): how a round goes, and every round so far. */
@Serializable
data object HumKey : NavKey

/** Record a hum and send it. [title] and [artist] are filled in when the song is known already. */
@Serializable
data class HumRecordKey(
    val title: String? = null,
    val artist: String? = null,
) : NavKey

/** "Listen together" (M21G). */
@Serializable
data object ListenKey : NavKey

/** What comes after the song we hear together. */
@Serializable
data object ListenQueueKey : NavKey

/** Guess the song (M21E): how a round goes, and every round so far. */
@Serializable
data object ClipsKey : NavKey

/** Pick a song and the seconds of it. */
@Serializable
data object ClipKey : NavKey

/** "Who sent it?" (M21E): what waits and every round so far. */
@Serializable
data object WhoKey : NavKey

/** One round of "Who sent it?": five questions, or how it went. */
@Serializable
data class WhoRoundKey(
    val roundId: String,
) : NavKey

/** One guessing round, whatever it asks of me: listen and guess, wait, say whether it counts, or look at it again. */
@Serializable
data class GuessKey(
    val roundId: String,
) : NavKey
