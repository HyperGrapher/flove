package com.hypergrapher.flove.feature.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.feed.AnsweredQuestion
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedChip
import com.hypergrapher.flove.core.model.feed.FeedContext
import com.hypergrapher.flove.core.model.feed.FeedFilters
import com.hypergrapher.flove.core.model.feed.FeedTypes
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
    private val noon = Instant.parse("2026-12-17T11:00:00Z")

    private fun event(
        id: String,
        type: String,
        actor: String? = partner,
        subjectType: String? = null,
        subjectId: String? = null,
        payload: String = "{}",
        at: Instant = noon,
    ) = FeedEvent(
        id = id,
        coupleId = "couple",
        actorId = actor,
        type = type,
        subjectType = subjectType,
        subjectId = subjectId,
        day = today,
        payloadJson = payload,
        silent = false,
        createdAt = at,
    )

    private fun answer(
        id: String,
        key: String,
        actor: String? = partner,
        at: Instant = noon,
    ) = event(
        id,
        FeedTypes.QUESTION_ANSWERED,
        actor = actor,
        subjectType = "question",
        subjectId = key,
        payload = """{"set_id":"set-1","question_key":"$key"}""",
        at = at,
    )

    private fun sample(): List<FeedEvent> =
        listOf(
            event("paired", FeedTypes.PAIRED, actor = null, at = noon.minusSeconds(7200)),
            answer("partner-answer", "q.en.dream_trip"),
            answer("my-answer", "q.en.morning", actor = me, at = noon.minusSeconds(3600)),
            event(
                "msg-1",
                FeedTypes.THREAD_MESSAGE,
                subjectType = "question",
                subjectId = "q.en.morning",
                at = noon.plusSeconds(60),
            ),
            event(
                "msg-2",
                FeedTypes.THREAD_MESSAGE,
                subjectType = "question",
                subjectId = "q.en.morning",
                at = noon.plusSeconds(120),
            ),
            event("done", FeedTypes.QUESTIONS_COMPLETED, actor = null, at = noon.minusSeconds(10800)),
        )

    private fun state(
        events: List<FeedEvent>,
        filters: FeedFilters = FeedFilters(),
        read: Set<String> = setOf("paired", "done"),
    ): FeedUiState {
        val context =
            FeedContext(
                me = me,
                readEventIds = read,
                myAnswers = setOf(AnsweredQuestion("set-1", "q.en.morning")),
            )
        val items = FeedBuilder.items(events, context)
        val visible = FeedBuilder.filter(items, filters, me, today)
        return FeedUiState(
            loaded = true,
            sections = FeedBuilder.days(FeedBuilder.rows(visible)),
            filters = filters,
            needsYouCount = FeedBuilder.needsYouCount(items),
            unreadCount = FeedBuilder.unreadCount(items),
            hasEvents = events.isNotEmpty(),
            me = me,
            partnerName = "Deniz",
            today = today,
        )
    }

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: FeedUiState,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { FeedContent(state) }
    }

    @Test fun mixed_modern_en() =
        shoot("Feed_Mixed", FloveDevice.Modern, FloveLocale.En, state(sample()))

    @Test fun mixed_small_de() =
        shoot("Feed_Mixed", FloveDevice.Small, FloveLocale.De, state(sample()))

    @Test fun needsYou_modern_en() =
        shoot(
            "Feed_NeedsYou",
            FloveDevice.Modern,
            FloveLocale.En,
            state(sample(), FeedFilters(chip = FeedChip.NeedsYou)),
        )

    @Test fun empty_small_de() =
        shoot("Feed_Empty", FloveDevice.Small, FloveLocale.De, FeedUiState(loaded = true, today = today))

    @Test fun filteredEmpty_modern_en() =
        shoot(
            "Feed_FilteredEmpty",
            FloveDevice.Modern,
            FloveLocale.En,
            state(sample(), FeedFilters(chip = FeedChip.NeedsYou, includeMine = false)).copy(
                sections = emptyList(),
                hasEvents = true,
            ),
        )
}
