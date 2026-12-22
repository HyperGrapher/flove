package com.hypergrapher.flove.feature.calendar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Review M13 2026-12-22, M5: the three failures that were silent are on screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class CalendarContentTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun m5AFailedAnswerIsShownOnTheDetail() {
        val state = CalendarScreenshotTest.detailState(CalendarScreenshotTest.partnerPlanned())
        rule.setContent {
            FloveTheme {
                EventContent(
                    state.copy(actionFailed = FloveError.Network),
                    CalendarScreenshotTest.US_CLOCK,
                    CalendarScreenshotTest.noEventActions(),
                )
            }
        }
        rule.onNodeWithText("reach Flove", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun m5AFailedBirthdayIsSaidOnThePrompt() {
        val state =
            CalendarScreenshotTest.calendarState(
                CalendarScreenshotTest.TODAY,
                emptyMap(),
                birthdayMissing = true,
            )
        rule.setContent {
            FloveTheme {
                CalendarContent(
                    state.copy(birthdayFailed = true),
                    CalendarScreenshotTest.US_CLOCK,
                    CalendarScreenshotTest.noCalendarActions(),
                )
            }
        }
        rule
            .onNodeWithText(
                "That didn't save. Try again.",
                useUnmergedTree = true,
            ).performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun m5AFailedSaveIsShownInTheEditor() {
        val state = CalendarScreenshotTest.editorState(CalendarScreenshotTest.timedForm())
        rule.setContent {
            FloveTheme {
                EventEditorContent(
                    state.copy(saveFailed = FloveError.Network),
                    CalendarScreenshotTest.US_CLOCK,
                    CalendarScreenshotTest.noEditorActions(),
                )
            }
        }
        rule.onNodeWithText("reach Flove", substring = true).assertIsDisplayed()
    }

    @Test
    fun m4TheDiscardSheetOffersBothWays() {
        var kept = 0
        var discarded = 0
        val state = CalendarScreenshotTest.editorState(CalendarScreenshotTest.timedForm())
        rule.setContent {
            FloveTheme {
                EventEditorContent(
                    state.copy(askDiscard = true),
                    CalendarScreenshotTest.US_CLOCK,
                    CalendarScreenshotTest.noEditorActions().copy(
                        onKeepEditing = { kept++ },
                        onDiscard = { discarded++ },
                    ),
                )
            }
        }
        rule.onNodeWithText("Keep editing").performClick()
        rule.onNodeWithText("Discard").performClick()
        assertEquals(1, kept)
        assertEquals(1, discarded)
    }
}
