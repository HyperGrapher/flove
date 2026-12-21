package com.hypergrapher.flove.core.model.feed

import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.OpenLinks
import com.hypergrapher.flove.core.model.OpenTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** M11: the memory rows of the feed (docs/design/05-feed.md §1 and the memory rules of 04-screens.md). */
class MemoryFeedTest {
    private val me = "me"
    private val partner = "partner"
    private val today = LocalDate.of(2026, 12, 20)
    private val noon = Instant.parse("2026-12-20T12:00:00Z")

    private fun memoryEvent(
        id: String,
        type: String,
        memory: String = "m1",
        actor: String? = partner,
        at: Instant = noon,
    ) = FeedEvent(
        id = id,
        coupleId = "couple",
        actorId = actor,
        type = type,
        subjectType = "memory",
        subjectId = memory,
        day = today,
        payloadJson = """{"title":"Lake day"}""",
        silent = false,
        createdAt = at,
    )

    private fun context(
        memoryIds: Set<String> = setOf("m1"),
        sided: Set<String> = emptySet(),
        titles: Map<String, String> = mapOf("m1" to "Lake day"),
        complete: Boolean = true,
    ) = FeedContext(
        me = me,
        readEventIds = emptySet(),
        myAnswers = emptySet(),
        today = today,
        titles = titles,
        now = noon,
        memoryIds = memoryIds,
        myMemorySideIds = sided,
        memoriesComplete = complete,
    )

    @Test
    fun memoryEventsAreMemoryActivities() {
        FeedTypes.MEMORY_EVENTS.forEach { type ->
            assertEquals(ActivityType.Memory, FeedActivity.of(type, "memory"))
        }
    }

    @Test
    fun partnersNewMemoryIsNeedsYouUntilMySideIsWritten() {
        val created = memoryEvent("e1", FeedTypes.MEMORY_CREATED)
        val waiting = FeedBuilder.items(listOf(created), context()).single()
        assertTrue(waiting.needsYou)
        assertEquals("Lake day", waiting.title)

        val written = FeedBuilder.items(listOf(created), context(sided = setOf("m1"))).single()
        assertFalse(written.needsYou)
    }

    @Test
    fun myOwnMemoryIsNeverNeedsYou() {
        val mine = memoryEvent("e1", FeedTypes.MEMORY_CREATED, actor = me)
        assertFalse(FeedBuilder.items(listOf(mine), context()).single().needsYou)
    }

    @Test
    fun sideAndPhotoEventsAreNotNeedsYou() {
        val events =
            listOf(
                memoryEvent("e1", FeedTypes.MEMORY_SIDE_ADDED, at = noon),
                memoryEvent("e2", FeedTypes.MEMORY_PHOTO_ADDED, at = noon.minusSeconds(60)),
            )
        FeedBuilder.items(events, context()).forEach { assertFalse(it.needsYou) }
    }

    @Test
    fun rowsOfMemoriesThePhoneNoLongerHasAreHidden() {
        val gone = memoryEvent("e1", FeedTypes.MEMORY_CREATED, memory = "deleted")
        val items = FeedBuilder.items(listOf(gone), context(memoryIds = setOf("m1")))
        assertTrue(items.isEmpty())
    }

    @Test
    fun memoryRowsOpenTheirMemory() {
        assertEquals(
            OpenTarget.Memory("m1"),
            FeedTargets.of(memoryEvent("e1", FeedTypes.MEMORY_PHOTO_ADDED)),
        )
    }

    @Test
    fun memoryPushLinksParseToTheMemory() {
        assertEquals(OpenTarget.Memory("m1"), OpenLinks.parse("flove://open/memory/m1"))
        assertEquals(null, OpenLinks.parse("flove://open/memory"))
    }

    // M2: the ask is a Needs-you row until my side is written.
    @Test
    fun anAskForMySideIsNeedsYouUntilItIsWritten() {
        val asked = memoryEvent("e1", FeedTypes.MEMORY_SIDE_ASKED)
        assertEquals(ActivityType.Memory, FeedActivity.of(FeedTypes.MEMORY_SIDE_ASKED, "memory"))
        assertTrue(FeedBuilder.items(listOf(asked), context()).single().needsYou)
        assertFalse(FeedBuilder.items(listOf(asked), context(sided = setOf("m1"))).single().needsYou)
    }

    // L9: with a capped list (500) a missing memory may just be older than the cap, so its rows stay.
    @Test
    fun rowsStayWhenTheMemoryListMayBeIncomplete() {
        val old = memoryEvent("e1", FeedTypes.MEMORY_CREATED, memory = "old")
        val items = FeedBuilder.items(listOf(old), context(memoryIds = setOf("m1"), complete = false))
        assertEquals(1, items.size)
    }
}
