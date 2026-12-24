@file:Suppress("MagicNumber", "TooManyFunctions", "LargeClass")

package com.hypergrapher.flove.film

import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.HandCard
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.TodayCardState
import com.hypergrapher.flove.core.model.calendar.Attendees
import com.hypergrapher.flove.core.model.calendar.CalendarEvent
import com.hypergrapher.flove.core.model.calendar.ComingUpBoard
import com.hypergrapher.flove.core.model.calendar.EventAnswer
import com.hypergrapher.flove.core.model.calendar.EventKind
import com.hypergrapher.flove.core.model.calendar.EventOccurrence
import com.hypergrapher.flove.core.model.calendar.NextTogether
import com.hypergrapher.flove.core.model.calendar.Recurrence
import com.hypergrapher.flove.core.model.calendar.TogetherCountdown
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedContext
import com.hypergrapher.flove.core.model.feed.FeedFilters
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.games.GameStory
import com.hypergrapher.flove.core.model.games.TrendPoint
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterStatus
import com.hypergrapher.flove.core.model.letters.LetterTrigger
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.MemorySide
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.rituals.FeelingsState
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.model.streak.CoupleStats
import com.hypergrapher.flove.core.model.streak.StreakDay
import com.hypergrapher.flove.core.model.streak.StreakDayStatus
import com.hypergrapher.flove.core.model.streak.StreakState
import com.hypergrapher.flove.core.model.streak.StreakToday
import com.hypergrapher.flove.core.testing.ExtrasFixtures
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.filmPhoto
import com.hypergrapher.flove.feature.calendar.CalendarUiState
import com.hypergrapher.flove.feature.feed.FeedUiState
import com.hypergrapher.flove.feature.home.ComingUpUiState
import com.hypergrapher.flove.feature.home.HomeUiState
import com.hypergrapher.flove.feature.home.TodayCardUi
import com.hypergrapher.flove.feature.memories.MemoriesUiState
import com.hypergrapher.flove.feature.memories.MemoryDetailState
import com.hypergrapher.flove.feature.us.UsUiState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** What the recorded couple has on the tabs besides the games. */
object FilmDays {
    val today: LocalDate = LocalDate.of(2026, 12, 24)
    private val zone = ZoneId.of("Europe/Berlin")
    private val now = FilmGames.now

    private val since: LocalDate = LocalDate.ofEpochDay(11153)
    private val meet: LocalDate = LocalDate.of(2027, 6, 21)
    private val days = ChronoUnit.DAYS.between(since, today)
    const val NEXT_TITLE = "Summer together"

    private fun at(
        day: LocalDate,
        hour: Int,
        minute: Int = 0,
    ): Instant = day.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant()

    // --- Home

    private val oneYear =
        OnThisDayMemory("m9", "The two of us", today.minusYears(1), null, path(11), 1)

    val home =
        HomeUiState(
            myName = FilmGames.ME,
            partnerName = FilmGames.PARTNER,
            myAvatar = FilmGames.myAvatar,
            partnerAvatar = FilmGames.partnerAvatar,
            togetherSince = since,
            daysTogether = days,
            today =
                TodayCardUi(TodayCardState.SeeAnswers, 4, 4, 4, QuestionKind.entries.map { HandCard(it, true, true) }),
            tonight = TonightState(today, null, true, at(today, 18, 10), null),
            nudgesToday = 2,
            feelings =
                FeelingsState(
                    mine = Feeling("happy", at(today, 17), Instant.MAX),
                    partner = Feeling("miss_you", at(today, 18), Instant.MAX),
                ),
            streakCurrent = 18,
            onThisDay = oneYear,
            onThisDayPhoto = "https://film.test/11",
            partnerHere = true,
            hour = 20,
        )

    private fun event(
        id: String,
        title: String,
        kind: EventKind,
        allDay: Boolean = false,
        together: Boolean = false,
        who: Attendees = Attendees.Both,
    ) = CalendarEvent(
        id = id,
        title = title,
        notes = null,
        kind = kind,
        allDay = allDay,
        together = together,
        recurrence = Recurrence.None,
        who = who,
        reminders = emptyList(),
        auto = false,
        personId = null,
        createdBy = "me",
        hidden = false,
        myResponse = EventAnswer.Yes,
        partnerResponse = EventAnswer.Yes,
    )

    private fun on(
        event: CalendarEvent,
        day: LocalDate,
        hour: Int = 0,
    ) = EventOccurrence(event, day, at(day, hour), null)

    private val airport = event("air", NEXT_TITLE, EventKind.Trip, allDay = true, together = true)
    private val film = event("film", "Same film, same time", EventKind.Date)
    private val call = event("call", "Long video call", EventKind.Date)
    private val year = event("year", "Midnight call, twice", EventKind.Plan)
    private val occurrences =
        listOf(
            on(call, today, 21),
            on(film, today.plusDays(3), 20),
            on(year, LocalDate.of(2026, 12, 31), 23),
            on(event("walk", "Sunset walk on the phone", EventKind.Plan), LocalDate.of(2026, 12, 19), 17),
            on(event("post", "Letters by post", EventKind.Plan), LocalDate.of(2026, 12, 11), 12),
            on(event("cook", "Cook together on video", EventKind.Date), LocalDate.of(2026, 12, 6), 19),
            on(airport, meet),
        )
    private val next = NextTogether("air", NEXT_TITLE, EventKind.Trip, true, at(meet, 0))
    private val untilMeet = TogetherCountdown.Days(ChronoUnit.DAYS.between(today, meet))

    val comingUp =
        ComingUpUiState(
            loaded = true,
            board = ComingUpBoard(next, occurrences.take(3)),
            countdown = untilMeet,
            today = today,
            zone = zone,
            myId = "me",
        )

    fun calendar(selected: LocalDate) =
        CalendarUiState(
            loaded = true,
            zone = zone,
            today = today,
            selected = selected,
            days = occurrences.groupBy { it.day },
            comingUp = occurrences.filter { it.day > today }.sortedBy { it.day }.take(3),
            next = next,
            countdown = untilMeet,
            now = now,
            myId = "me",
            myName = FilmGames.ME,
            myInitial = "B",
            partnerName = FilmGames.PARTNER,
            partnerInitial = "S",
        )

    // --- Explore

    val explore =
        GameFixtures.playing.copy(
            story =
                GameStory(
                    rounds = 24,
                    learned = 61,
                    wishes = 9,
                    reactions = 212,
                    trend =
                        listOf(7, 8, 10, 9, 11, 13).mapIndexed { i, n ->
                            TrendPoint(Instant.parse("2026-1${i / 2}-0${i + 2}T19:00:00Z"), n, 16)
                        },
                ),
        )
    val extras = ExtrasFixtures.full

    // --- Memories: two moments

    private fun path(
        n: Int,
        wide: Boolean = n == 11,
    ) = (if (wide) filmPhoto(n, 1200, 900) else filmPhoto(n)) + ".webp"

    private const val STAMP = "2026-12-20T20:00:00Z"
    const val SIDE_MINE = "I looked at you more than at the view. I would do it all again tomorrow."
    const val SIDE_THEIRS = "The moment we stopped talking and just stood there. I still have that quiet with me."

    private fun plain(s: String) = String(java.util.Base64.getDecoder().decode(s))

    private fun memory(
        id: String,
        title: String,
        place: String,
        day: LocalDate,
        numbers: List<Int>,
    ): Memory {
        val photos = numbers.mapIndexed { i, n -> MemoryPhoto("$id-$i", id, path(n), 900, 1200, i) }
        return Memory(
            id = id,
            title = title,
            happenedOn = day,
            placeName = place,
            createdBy = "me",
            coverPhotoId = photos.first().id,
            photos = photos,
            sides =
                listOf(
                    MemorySide(id, "me", SIDE_MINE, Instant.parse(STAMP)),
                    MemorySide(id, "partner", SIDE_THEIRS, Instant.parse(STAMP)),
                ),
            createdAt = Instant.parse(STAMP),
            updatedAt = Instant.parse(STAMP),
        )
    }

    val timeline =
        listOf(
            memory(
                "m1",
                plain("TWVldGluZyBpbiBBZGFuYQ=="),
                plain("QWRhbmE="),
                LocalDate.ofEpochDay(20491),
                listOf(3, 5, 6),
            ),
            memory(
                "m2",
                plain("Rmlyc3QgbWVldGluZyBhZnRlciB5ZWFycw=="),
                plain("SXptaXI="),
                LocalDate.ofEpochDay(20432),
                listOf(7, 8, 9, 4),
            ),
        )
    private val urls =
        (timeline.flatMap { m -> m.photos.flatMap { listOf(it.path, it.smallPath) } } + smallPhotoPath(path(11)))
            .associateWith { "https://film.test/$it" }

    val memories =
        MemoriesUiState(
            memories = timeline,
            onThisDay = oneYear,
            myId = "me",
            myName = FilmGames.ME,
            partnerId = "partner",
            partnerName = FilmGames.PARTNER,
            urls = urls,
        )

    fun detail(memory: Memory) =
        MemoryDetailState(
            memory = memory,
            myId = "me",
            myName = FilmGames.ME,
            partnerId = "partner",
            partnerName = FilmGames.PARTNER,
            urls = urls,
        )

    // --- Us

    val us =
        UsUiState(
            myId = "me",
            myName = FilmGames.ME,
            partnerName = FilmGames.PARTNER,
            myAvatar = FilmGames.myAvatar,
            partnerAvatar = FilmGames.partnerAvatar,
            togetherSince = since,
            daysTogether = days,
            today = today,
            streak =
                StreakState(
                    current = 18,
                    longest = 41,
                    freezesLeft = 2,
                    freezesMax = 2,
                    days = (6L downTo 0L).map { StreakDay(today.minusDays(it), StreakDayStatus.Done) },
                    today = StreakToday(today, meDone = true, partnerDone = true, done = true),
                ),
            stats =
                CoupleStats(
                    questionsRevealed = 214,
                    answersCompared = 186,
                    answersMatched = 121,
                    daysRatedTogether = 73,
                    notesInJar = 48,
                ),
            latestNote =
                Appreciation(
                    id = "n1",
                    fromUser = "partner",
                    toUser = "me",
                    body = "Thank you for staying on the phone until I fell asleep.",
                    day = today.minusDays(1),
                    heartedAt = null,
                    createdAt = at(today.minusDays(1), 23),
                ),
            extras = extras,
            premium = true,
            lettersReady = 1,
            lettersSealed = 3,
        )

    // --- Feed

    private fun fed(
        id: String,
        type: String,
        minutes: Long,
        actor: String? = "partner",
        subject: Pair<String, String>? = null,
        payload: String = "{}",
        daysAgo: Long = 0,
    ) = FeedEvent(
        id = id,
        coupleId = "couple",
        actorId = actor,
        type = type,
        subjectType = subject?.first,
        subjectId = subject?.second,
        day = today.minusDays(daysAgo),
        payloadJson = payload,
        silent = false,
        createdAt = now.minusSeconds(minutes * 60 + daysAgo * 86_400),
    )

    private fun answered(
        id: String,
        item: String,
        minutes: Long,
        daysAgo: Long = 0,
    ) = fed(
        id,
        FeedTypes.QUESTION_ANSWERED,
        minutes,
        subject = "question" to item,
        payload = """{"set_id":"set-1","question_key":"$item"}""",
        daysAgo = daysAgo,
    )

    private fun thanks(
        id: String,
        body: String,
        minutes: Long,
        daysAgo: Long = 0,
    ) = fed(
        id,
        FeedTypes.APPRECIATION_SENT,
        minutes,
        subject = "appreciation" to id,
        payload = """{"body":"$body"}""",
        daysAgo = daysAgo,
    )

    private val events =
        listOf(
            thanks("a1", "Thank you for staying on the phone until I fell asleep.", 4),
            fed("mood", FeedTypes.MOOD_SET, 12, payload = """{"mood":"miss_you"}"""),
            fed("nudge", FeedTypes.NUDGE_SENT, 26),
            answered("q1", "item-song", 41),
            fed("rated", FeedTypes.DAY_RATED, 95),
            fed("ms", FeedTypes.STREAK_MILESTONE, 300, actor = null, payload = """{"days":18}"""),
            fed("t1", FeedTypes.THREAD_MESSAGE, 40, subject = "question" to "item-song", daysAgo = 1),
            answered("q2", "item-morning", 70, daysAgo = 1),
            thanks("a2", "For the photo of your breakfast. I felt like I was there.", 200, daysAgo = 1),
            fed("nudge2", FeedTypes.NUDGE_SENT, 320, daysAgo = 1),
            answered("q3", "item-dream", 60, daysAgo = 2),
            fed("mood2", FeedTypes.MOOD_SET, 180, payload = """{"mood":"happy"}""", daysAgo = 2),
            thanks("a3", "You listened. That was all I needed.", 400, daysAgo = 2),
            answered("q4", "item-home", 60, daysAgo = 3),
            fed("nudge3", FeedTypes.NUDGE_SENT, 100, daysAgo = 3),
        )

    fun feed(hearted: Boolean): FeedUiState {
        val context =
            FeedContext(
                me = "me",
                readEventIds = events.drop(6).map { it.id }.toSet(),
                myAnswers = emptySet(),
                today = today,
                openItemIds = setOf("item-song", "item-morning", "item-dream", "item-home"),
                titles =
                    mapOf(
                        "item-song" to "Which song is ours?",
                        "item-morning" to "What makes your morning better?",
                        "item-dream" to "Where would our dream trip go?",
                        "item-home" to "What makes a place feel like home?",
                    ),
                now = now,
            )
        val items = FeedBuilder.items(events, context)
        val visible = FeedBuilder.filter(items, FeedFilters(), "me", today)
        return FeedUiState(
            loaded = true,
            sections = FeedBuilder.days(FeedBuilder.rows(visible)),
            needsYouCount = FeedBuilder.needsYouCount(items),
            unreadCount = FeedBuilder.unreadCount(items),
            hasEvents = true,
            me = "me",
            partnerName = FilmGames.PARTNER,
            today = today,
            now = now,
            heartedNow = if (hearted) setOf("a1") else emptySet(),
        )
    }

    // --- Letters, on the partner's phone

    const val LETTER_TITLE = "Open on 24 December"

    /** Drawn over in the film. */
    const val LETTER = "·\n\n·\n\n·\n\n·"

    private fun letter(
        id: String,
        title: String,
        occasion: LetterOccasion,
        trigger: LetterTrigger,
        opens: LocalDate? = null,
        status: LetterStatus = LetterStatus.Sealed,
    ) = Letter(
        id = id,
        fromUser = "me",
        toUser = "partner",
        title = title,
        occasion = occasion,
        trigger = trigger,
        openAt = opens?.let { at(it, 18) },
        triggerMoods = emptyList(),
        status = status,
        sealedAt = at(LocalDate.of(2026, 12, 20), 22),
        deliveredAt = at(today, 18).takeIf { status != LetterStatus.Sealed },
        openedAt = now.takeIf { status == LetterStatus.Opened },
        createdAt = at(LocalDate.of(2026, 12, 20), 21),
    )

    val letters =
        listOf(
            letter("l1", LETTER_TITLE, LetterOccasion.Date, LetterTrigger.Date, today, LetterStatus.Delivered),
            letter("l2", "Open when you miss me", LetterOccasion.MissMe, LetterTrigger.Mood),
            letter("l3", "Open when you can't sleep", LetterOccasion.CantSleep, LetterTrigger.Mood),
            letter(
                "l4",
                "Open on our anniversary",
                LetterOccasion.Anniversary,
                LetterTrigger.Date,
                since.withYear(2027),
            ),
        )
    val letterOpened = letters.first().copy(status = LetterStatus.Opened, openedAt = now)
}
