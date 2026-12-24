package com.hypergrapher.flove.core.model.feed

import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.FeedEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** M20: a yes to sharing locations waits for mine, once; arrivals only tell. */
class LocationFeedTest {
    private val noon = Instant.parse("2026-12-20T12:00:00Z")

    private fun event(
        id: String,
        type: String,
        payload: String,
        actor: String = "partner",
        at: Instant = noon,
    ) = FeedEvent(id, "couple", actor, type, "location", null, LocalDate.of(2026, 12, 20), payload, false, at)

    private fun waiting(
        asked: Boolean,
        vararg events: FeedEvent,
    ): List<String> =
        FeedBuilder
            .items(
                events.toList(),
                FeedContext(
                    me = "me",
                    readEventIds = emptySet(),
                    myAnswers = emptySet(),
                    now = noon,
                    locationAsked = asked,
                ),
            ).filter { it.needsYou }
            .map { it.event.id }

    private val yes = """{"on":true}"""

    @Test
    fun onlyTheNewestYesWaitsAndOnlyUntilIAnswer() {
        val first = event("e1", FeedTypes.LOCATION_CONSENT_CHANGED, yes)
        val again = event("e2", FeedTypes.LOCATION_CONSENT_CHANGED, yes, at = noon.plusSeconds(60))
        assertEquals(listOf("e2"), waiting(true, first, again))
        assertTrue(waiting(false, first, again).isEmpty())
    }

    @Test
    fun aStopMyOwnYesAndAPlaceDoNotWait() {
        assertTrue(
            waiting(
                true,
                event("off", FeedTypes.LOCATION_CONSENT_CHANGED, """{"on":false}"""),
                event("mine", FeedTypes.LOCATION_CONSENT_CHANGED, yes, actor = "me"),
                event("home", FeedTypes.PLACE_ARRIVE, """{"title":"Home"}"""),
            ).isEmpty(),
        )
    }

    @Test
    fun allOfThemAreLocationActivities() =
        FeedTypes.LOCATION_EVENTS.forEach { assertEquals(ActivityType.Location, FeedActivity.of(it, "location")) }
}
