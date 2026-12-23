package com.hypergrapher.flove.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.hypergrapher.flove.core.designsystem.DayDial
import com.hypergrapher.flove.core.designsystem.FloveTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The dial is drawn while the heart travels, also back past midnight (crash on the S7, phone test of M17). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DayDialTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun everyChangeOfTheDayStartIsDrawnOnTheWay() {
        var start by mutableIntStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent { FloveTheme { DayDial(start, now = 700) {} } }
        // back past midnight again and again, then forward past it
        val starts = listOf(1320, 720, 1, 1439, 800, 300, 1200, 600, 0, 700, 1400, 660, 1380, 60, 0)
        starts.forEach { next ->
            start = next
            repeat(FRAMES) {
                rule.mainClock.advanceTimeBy(STEP_MILLIS)
                assertTrue(
                    rule
                        .onRoot()
                        .captureToImage()
                        .asAndroidBitmap()
                        .width > 0,
                )
            }
        }
    }

    private companion object {
        const val FRAMES = 5
        const val STEP_MILLIS = 400L
    }
}
