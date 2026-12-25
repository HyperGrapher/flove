package com.hypergrapher.flove.feature.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedChip
import com.hypergrapher.flove.core.model.feed.FeedContext
import com.hypergrapher.flove.core.model.feed.FeedFilters
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.Track
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FeedScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val me = "me-id"
    private val partner = "partner-id"
    private val today = LocalDate.of(2026, 12, 17)
    private val now = Instant.parse("2026-12-17T12:00:00Z")

    private fun event(
        id: String,
        type: String,
        actor: String? = partner,
        subjectType: String? = null,
        subjectId: String? = null,
        payload: String = "{}",
        daysAgo: Long = 0,
        minutesAgo: Long = 0,
    ) = FeedEvent(
        id = id,
        coupleId = "couple",
        actorId = actor,
        type = type,
        subjectType = subjectType,
        subjectId = subjectId,
        day = today.minusDays(daysAgo),
        payloadJson = payload,
        silent = false,
        createdAt = now.minusSeconds(minutesAgo * 60 + daysAgo * 86_400),
    )

    private fun answer(
        id: String,
        item: String,
        actor: String? = partner,
        daysAgo: Long = 0,
        minutesAgo: Long = 0,
    ) = event(
        id,
        FeedTypes.QUESTION_ANSWERED,
        actor = actor,
        subjectType = "question",
        subjectId = item,
        payload = """{"set_id":"set-1","question_key":"$item"}""",
        daysAgo = daysAgo,
        minutesAgo = minutesAgo,
    )

    private fun message(
        id: String,
        item: String,
        minutesAgo: Long,
        actor: String? = partner,
        daysAgo: Long = 0,
    ) = event(
        id,
        FeedTypes.THREAD_MESSAGE,
        actor = actor,
        subjectType = "question",
        subjectId = item,
        daysAgo = daysAgo,
        minutesAgo = minutesAgo,
    )

    // newest first, like the list (review M08 L6)
    private fun sample(): List<FeedEvent> =
        listOf(
            answer("partner-answer", "item-dream", minutesAgo = 14),
            message("msg-2", "item-morning", minutesAgo = 55),
            message("msg-1", "item-morning", minutesAgo = 58),
            answer("my-answer", "item-morning", actor = me, minutesAgo = 120),
            event("done", FeedTypes.QUESTIONS_COMPLETED, actor = me, daysAgo = 1, minutesAgo = 40),
            event("plan", FeedTypes.PREMIUM_CHANGED, actor = null, daysAgo = 1, minutesAgo = 300),
            answer("old-answer", "item-old", daysAgo = 3, minutesAgo = 20),
            event("paired", FeedTypes.PAIRED, actor = null, daysAgo = 9, minutesAgo = 10),
        )

    private fun longSample(): List<FeedEvent> =
        sample() +
            (1..10).map { n -> message("more-$n", "item-morning", minutesAgo = n * 20L, daysAgo = 12L + n / 4) }

    private fun rituals(hearted: Boolean): List<FeedEvent> =
        listOfNotNull(
            event(
                "appreciation",
                FeedTypes.APPRECIATION_SENT,
                subjectType = "appreciation",
                subjectId = "appr-1",
                payload = """{"body":"Thank you for making coffee before my early meeting. Tiny thing, huge day."}""",
                minutesAgo = 5,
            ),
            event(
                "heart",
                FeedTypes.APPRECIATION_HEARTED,
                actor = me,
                subjectType = "appreciation",
                subjectId = "appr-1",
                minutesAgo = 2,
            ).takeIf { hearted },
            event("rated", FeedTypes.DAY_RATED, minutesAgo = 25),
            event("asked", FeedTypes.FEELING_ASKED, minutesAgo = 12),
            event("mood", FeedTypes.MOOD_SET, payload = """{"mood":"miss_you"}""", minutesAgo = 50),
            event("mymood", FeedTypes.MOOD_SET, actor = me, payload = """{"mood":"tired"}""", minutesAgo = 200),
            event("nudge", FeedTypes.NUDGE_SENT, minutesAgo = 90),
        )

    // review M10 L9: the streak rows, a milestone with and without its day count, and a freeze
    private fun streakRows(): List<FeedEvent> =
        listOf(
            event("ms-30", FeedTypes.STREAK_MILESTONE, actor = null, payload = "{\"days\":30}", minutesAgo = 10),
            event("ms-none", FeedTypes.STREAK_MILESTONE, actor = null, minutesAgo = 80),
            event(
                "freeze",
                FeedTypes.STREAK_FREEZE_USED,
                actor = null,
                payload = "{\"day\":\"2026-12-17\"}",
                minutesAgo = 200,
            ),
        )

    // M13 follow-up (D-206): the partner's "Just me" event, added and changed, and a shared one beside it
    private fun calendarRows(): List<FeedEvent> =
        listOf(
            event(
                "own",
                FeedTypes.EVENT_CREATED,
                subjectType = "event",
                subjectId = "dentist",
                payload = """{"title":"Dentist","just_me":true}""",
                minutesAgo = 4,
            ),
            event(
                "own-changed",
                FeedTypes.EVENT_UPDATED,
                subjectType = "event",
                subjectId = "run",
                payload = """{"title":"Morning run","just_me":true}""",
                minutesAgo = 30,
            ),
            event(
                "shared",
                FeedTypes.EVENT_CREATED,
                subjectType = "event",
                subjectId = "dinner",
                payload = """{"title":"Dinner"}""",
                minutesAgo = 90,
            ),
        )

    // M21A: today's song, a reaction to mine, and a shared one the phone doesn't have yet
    private val songs =
        listOf(
            Song(
                "ferry",
                partner,
                SongRef(SongService.Spotify, "ferry0000000000000000b"),
                createdAt = now,
                track = Track("Slow Ferry", "Mira Sol"),
            ),
            Song(
                "lanterns",
                me,
                SongRef(SongService.YouTube, "lantern000a"),
                ownTitle = "Paper Lanterns",
                createdAt = now,
            ),
        ).associateBy { it.id }

    private fun songRows(): List<FeedEvent> =
        listOf(
            song("ours", FeedTypes.OUR_SONG_SET, "ferry", "{}", minutesAgo = 2),
            song("reacted", FeedTypes.SONG_REACTED, "lanterns", """{"reaction":"fire"}""", minutesAgo = 6),
            song("today", FeedTypes.SONG_SHARED, "ferry", """{"today":true}""", minutesAgo = 30),
            song("mine", FeedTypes.SONG_SHARED, "lanterns", """{"today":false}""", minutesAgo = 90, actor = me),
            song("later", FeedTypes.SONG_SHARED, "unknown", """{"today":false}""", minutesAgo = 120),
        )

    // M21D: a hum to guess, and what became of other rounds
    private fun humRows(): List<FeedEvent> =
        listOf(
            hum("sent", FeedTypes.ROUND_SENT, "{}", minutesAgo = 2),
            hum("guessed", FeedTypes.ROUND_GUESSED, "{}", minutesAgo = 8),
            hum("right", FeedTypes.ROUND_GUESSED, """{"verdict":"yes"}""", minutesAgo = 25, actor = me),
            hum("shown", FeedTypes.ROUND_GUESSED, """{"verdict":"gave_up"}""", minutesAgo = 70),
            hum("judged", FeedTypes.ROUND_JUDGED, """{"verdict":"close"}""", minutesAgo = 95),
            hum("clip", FeedTypes.ROUND_SENT, """{"kind":"clip"}""", minutesAgo = 120),
            hum("clip2", FeedTypes.ROUND_GUESSED, """{"kind":"clip","verdict":"yes"}""", minutesAgo = 130),
            hum("who", FeedTypes.WHO_STARTED, "{}", minutesAgo = 150),
            hum("who2", FeedTypes.WHO_ANSWERED, "{}", minutesAgo = 170),
        )

    private fun hum(
        id: String,
        type: String,
        payload: String,
        minutesAgo: Long,
        actor: String = partner,
    ) = event(id, type, actor, subjectType = "guess", subjectId = "r-$id", payload = payload, minutesAgo = minutesAgo)

    private fun song(
        id: String,
        type: String,
        song: String,
        payload: String,
        minutesAgo: Long,
        actor: String = partner,
    ) = event(id, type, actor, subjectType = "song", subjectId = song, payload = payload, minutesAgo = minutesAgo)

    private val titles =
        mapOf(
            "item-dream" to "Where would our dream trip go?",
            "item-morning" to "What makes your morning better?",
            "item-old" to "Which song is ours?",
        )

    private fun state(
        events: List<FeedEvent>,
        filters: FeedFilters = FeedFilters(),
        read: Set<String> = setOf("paired", "done", "plan"),
        undoVisible: Boolean = false,
    ): FeedUiState {
        val context =
            FeedContext(
                me = me,
                readEventIds = read,
                myAnswers = emptySet(),
                today = today,
                openItemIds = setOf("item-dream", "item-old"),
                titles = titles,
                songs = songs,
                guessIds = setOf("r-sent", "r-guessed"),
                now = now,
            )
        val items = FeedBuilder.items(events, context)
        val visible = FeedBuilder.filter(items, filters, me, today)
        return FeedUiState(
            loaded = true,
            sections = FeedBuilder.days(FeedBuilder.rows(visible)),
            filters = filters,
            needsYouCount = FeedBuilder.needsYouCount(items),
            unreadCount = FeedBuilder.unreadCount(items),
            hasEvents = FeedBuilder.filter(items, FeedFilters(), me, today).isNotEmpty(),
            me = me,
            partnerName = "Deniz",
            today = today,
            now = now,
            undoVisible = undoVisible,
        )
    }

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: FeedUiState,
        sheetOpen: Boolean = false,
        preview: FeedPreview = FeedPreview(),
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            FeedContent(state, initialSheetOpen = sheetOpen, preview = preview)
        }
    }

    @Test fun mixed_modern_en() = shoot("Feed_Mixed", FloveDevice.Modern, FloveLocale.En, state(sample()))

    @Test fun mixed_small_de() = shoot("Feed_Mixed", FloveDevice.Small, FloveLocale.De, state(sample()))

    // review M09 M4/M7: the appreciation text with "Heart it", the named mood and the locked rating
    @Test fun rituals_modern_en() =
        shoot(
            "Feed_Rituals",
            FloveDevice.Modern,
            FloveLocale.En,
            state(rituals(hearted = false)),
        )

    @Test fun rituals_small_de() =
        shoot(
            "Feed_Rituals",
            FloveDevice.Small,
            FloveLocale.De,
            state(rituals(hearted = false)),
        )

    @Test fun ritualsHearted_modern_en() =
        shoot("Feed_RitualsHearted", FloveDevice.Modern, FloveLocale.En, state(rituals(hearted = true)))

    @Test fun ritualsHearted_small_de() =
        shoot("Feed_RitualsHearted", FloveDevice.Small, FloveLocale.De, state(rituals(hearted = true)))

    @Test fun justMe_modern_en() = shoot("Feed_JustMe", FloveDevice.Modern, FloveLocale.En, state(calendarRows()))

    @Test fun justMe_small_de() = shoot("Feed_JustMe", FloveDevice.Small, FloveLocale.De, state(calendarRows()))

    @Test fun streak_modern_en() = shoot("Feed_Streak", FloveDevice.Modern, FloveLocale.En, state(streakRows()))

    @Test fun streak_small_de() = shoot("Feed_Streak", FloveDevice.Small, FloveLocale.De, state(streakRows()))

    @Test fun needsYou_modern_en() =
        shoot(
            "Feed_NeedsYou",
            FloveDevice.Modern,
            FloveLocale.En,
            state(sample(), FeedFilters(chip = FeedChip.NeedsYou)),
        )

    @Test fun needsYou_small_de() =
        shoot(
            "Feed_NeedsYou",
            FloveDevice.Small,
            FloveLocale.De,
            state(sample(), FeedFilters(chip = FeedChip.NeedsYou)),
        )

    @Test fun unread_modern_en() =
        shoot("Feed_Unread", FloveDevice.Modern, FloveLocale.En, state(sample(), FeedFilters(chip = FeedChip.Unread)))

    @Test fun unread_small_de() =
        shoot("Feed_Unread", FloveDevice.Small, FloveLocale.De, state(sample(), FeedFilters(chip = FeedChip.Unread)))

    @Test fun includeMine_modern_en() =
        shoot("Feed_IncludeMine", FloveDevice.Modern, FloveLocale.En, state(sample(), FeedFilters(includeMine = true)))

    @Test fun filterSheet_modern_en() =
        shoot("Feed_FilterSheet", FloveDevice.Modern, FloveLocale.En, state(sample()), sheetOpen = true)

    @Test fun filterSheet_small_de() =
        shoot("Feed_FilterSheet", FloveDevice.Small, FloveLocale.De, state(sample()), sheetOpen = true)

    @Test fun datePill_small_de() =
        shoot(
            "Feed_DatePill",
            FloveDevice.Small,
            FloveLocale.De,
            state(sample()),
            preview = FeedPreview(datePill = true),
        )

    // Review M08 H4: the last row and the "New activity" pill must clear the tab bar's space.
    @Test fun scrolledToEnd_modern_en() =
        shoot(
            "Feed_ScrolledToEnd",
            FloveDevice.Modern,
            FloveLocale.En,
            state(longSample()),
            preview = FeedPreview(newActivity = true, scrollToEnd = true),
        )

    @Test fun scrolledToEnd_small_de() =
        shoot(
            "Feed_ScrolledToEnd",
            FloveDevice.Small,
            FloveLocale.De,
            state(longSample()),
            preview = FeedPreview(newActivity = true, scrollToEnd = true),
        )

    @Test fun undo_modern_en() =
        shoot(
            "Feed_Undo",
            FloveDevice.Modern,
            FloveLocale.En,
            state(sample(), undoVisible = true),
        )

    @Test fun empty_modern_en() =
        shoot("Feed_Empty", FloveDevice.Modern, FloveLocale.En, FeedUiState(loaded = true, today = today, now = now))

    @Test fun empty_small_de() =
        shoot("Feed_Empty", FloveDevice.Small, FloveLocale.De, FeedUiState(loaded = true, today = today, now = now))

    @Test fun filteredEmpty_modern_en() =
        shoot(
            "Feed_FilteredEmpty",
            FloveDevice.Modern,
            FloveLocale.En,
            state(sample(), FeedFilters(chip = FeedChip.NeedsYou)).copy(sections = emptyList(), hasEvents = true),
        )

    @Test fun filteredEmpty_small_de() =
        shoot(
            "Feed_FilteredEmpty",
            FloveDevice.Small,
            FloveLocale.De,
            state(sample(), FeedFilters(chip = FeedChip.NeedsYou)).copy(sections = emptyList(), hasEvents = true),
        )

    @Test fun songs_modern_en() = shoot("Feed_Songs", FloveDevice.Modern, FloveLocale.En, state(songRows()))

    @Test fun songs_small_de() = shoot("Feed_Songs", FloveDevice.Small, FloveLocale.De, state(songRows()))

    @Test fun hums_modern_en() = shoot("Feed_Hums", FloveDevice.Modern, FloveLocale.En, state(humRows()))

    @Test fun hums_small_de() = shoot("Feed_Hums", FloveDevice.Small, FloveLocale.De, state(humRows()))
}
