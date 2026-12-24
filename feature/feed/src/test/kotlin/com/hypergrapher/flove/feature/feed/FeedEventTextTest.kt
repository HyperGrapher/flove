package com.hypergrapher.flove.feature.feed

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.feed.FeedBuilder
import com.hypergrapher.flove.core.model.feed.FeedContext
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.feed.FeedTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** The row texts of calendar events, "Just me" ones included (M13 follow-up, D-206). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedEventTextTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun item(
        type: String,
        payload: String,
    ): FeedItem {
        val event =
            FeedEvent(
                "e",
                "couple",
                "partner",
                type,
                "event",
                "dentist",
                LocalDate.of(2026, 12, 22),
                payload,
                false,
                Instant.EPOCH,
            )
        return FeedBuilder
            .items(
                listOf(event),
                FeedContext(me = "me", readEventIds = emptySet(), myAnswers = emptySet()),
            ).single()
    }

    private fun text(
        item: FeedItem,
        mine: Boolean = false,
    ) = eventText(context, mine, "Deniz", item.title, item)

    @Test
    fun theOtherOnesJustMeEventReadsAsTheirs() {
        val added = item(FeedTypes.EVENT_CREATED, """{"title":"Dentist","just_me":true}""")
        assertTrue(added.justMe)
        assertFalse("nothing to respond to", added.needsYou)
        assertEquals("Deniz added Dentist (just for Deniz)", text(added))
        assertEquals("You added Dentist (just for you)", text(added, mine = true))
        val changed = item(FeedTypes.EVENT_UPDATED, """{"title":"Dentist","just_me":true}""")
        assertEquals("Deniz changed Dentist (just for Deniz)", text(changed))
        assertEquals("You changed Dentist (just for you)", text(changed, mine = true))
    }

    @Test
    fun otherEventsReadAsPlanned() {
        val planned = item(FeedTypes.EVENT_CREATED, """{"title":"Dinner"}""")
        assertFalse(planned.justMe)
        assertEquals("Deniz planned Dinner", text(planned))
    }

    @Test
    fun arrivalsNameThePlace() {
        fun placed(
            item: FeedItem,
            mine: Boolean = false,
        ) = locationText(context, mine, "Deniz", item.title, item)
        val arrived = item(FeedTypes.PLACE_ARRIVE, """{"title":"Home"}""")
        assertEquals("Deniz arrived at Home", placed(arrived))
        assertEquals("You arrived at Home", placed(arrived, mine = true))
        assertEquals("Deniz left Home", placed(item(FeedTypes.PLACE_LEAVE, """{"title":"Home"}""")))
        assertEquals("Deniz made it to you", placed(item(FeedTypes.TRIP_ARRIVED, "{}")))
    }
}
