package com.hypergrapher.flove.feature.feed

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.feed.RelativeTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Review M08 M5: the words of the row time in English and German. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RelativeLabelTest {
    private val zone = ZoneId.of("UTC")
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun text(time: RelativeTime) = relativeText(context, time, zone)

    @Test
    @Config(qualifiers = "en")
    fun english() {
        assertEquals("now", text(RelativeTime.Now))
        assertEquals("5 min", text(RelativeTime.Minutes(5)))
        assertEquals("2 h", text(RelativeTime.Hours(2)))
        assertTrue(text(RelativeTime.Yesterday(LocalTime.of(21, 40))).startsWith("Yesterday "))
        assertTrue(text(RelativeTime.OnDate(LocalDate.of(2026, 12, 8), LocalTime.of(9, 5))).contains("Dec"))
    }

    @Test
    @Config(qualifiers = "de")
    fun german() {
        assertEquals("jetzt", text(RelativeTime.Now))
        assertEquals("vor 5 Min.", text(RelativeTime.Minutes(5)))
        assertEquals("vor 2 Std.", text(RelativeTime.Hours(2)))
        assertTrue(text(RelativeTime.Yesterday(LocalTime.of(21, 40))).startsWith("Gestern "))
        assertTrue(text(RelativeTime.OnDate(LocalDate.of(2026, 12, 8), LocalTime.of(9, 5))).contains("Dez"))
    }
}
