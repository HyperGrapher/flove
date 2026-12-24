package com.hypergrapher.flove.feature.location

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneOffset

/** L7: "Since 09:30" said nothing about which day. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SinceTextTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theDayIsSaidWhenItWasNotToday() {
        val now = Instant.parse("2026-12-24T18:00:00Z")
        rule.setContent {
            Column {
                listOf("2026-12-24T09:30:00Z", "2026-12-23T23:30:00Z", "2026-12-20T09:30:00Z").forEach {
                    Text(sinceText(Instant.parse(it), now, ZoneOffset.UTC))
                }
            }
        }
        rule.onAllNodesWithText("Since", substring = true).assertCountEquals(3)
        rule.onAllNodesWithText("yesterday", substring = true).assertCountEquals(1)
        rule.onAllNodesWithText("Dec 20", substring = true).assertCountEquals(1)
    }
}
