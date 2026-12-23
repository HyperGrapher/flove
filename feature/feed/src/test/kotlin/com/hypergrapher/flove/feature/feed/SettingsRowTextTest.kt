package com.hypergrapher.flove.feature.feed

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Review M17 L6: the feed row of a changed day start or time zone says what it is now. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsRowTextTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun clock(hours: String) =
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, hours)

    @Test
    fun l6_theNewTimeAndCityAreNamed() {
        clock("24")
        assertEquals(
            "Deniz changed when your day starts, to 06:00. It counts from the next day.",
            settingsText(context, false, "Deniz", "day_start", minutes = 360),
        )
        assertEquals(
            "You changed the time zone of your day to New York",
            settingsText(context, true, "Deniz", "timezone", timezone = "America/New_York"),
        )
        clock("12")
        assertEquals(
            "You changed when your day starts, to 6:00 AM. It counts from the next day.",
            settingsText(context, true, "Deniz", "day_start", minutes = 360).replace('\u202F', ' '),
        )
    }

    @Test
    fun l6_aRowWithoutTheValueReadsAsBefore() {
        assertEquals(
            "Deniz changed the time zone of your day",
            settingsText(context, false, "Deniz", "timezone"),
        )
    }
}
