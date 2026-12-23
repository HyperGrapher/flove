package com.hypergrapher.flove.core.designsystem

import android.provider.Settings
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.designsystem.games.BreathingCircle
import com.hypergrapher.flove.core.designsystem.games.TypeMark
import com.hypergrapher.flove.core.model.HandCard
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.games.GameType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MotionTest {
    @get:Rule val rule = createComposeRule()

    private val resolver =
        ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver

    /** Everything that moves on its own, one after the other. */
    private val pictures: List<Pair<String, @Composable () -> Unit>> =
        listOf(
            "scene" to { SceneArt(Scene.Moon) },
            "heartbeat" to { BigLoveButton("love", {}) },
            "waves" to { Box(Modifier.padding(24.dp).size(56.dp).heartWaves(FloveTheme.colors.rose)) },
            "skeleton" to { SkeletonBox(Modifier.size(80.dp)) },
            "deck" to { QuestionDeck(QuestionKind.entries.map { HandCard(it) }) },
            "faces" to { JoinedFaces(HeroPerson("Ada"), HeroPerson("Deniz", here = true), onHeart = {}) },
            "gameMark" to { TypeMark(GameType.ThisOrThat) },
            "breathing" to { BreathingCircle("In", "Out", "Breathe") },
        )

    private var shown by mutableStateOf(0)

    private fun run(millis: Long) {
        rule.mainClock.advanceTimeBy(millis)
        rule.waitForIdle()
    }

    private fun picture() = rule.onNodeWithTag(PICTURE).captureToImage().asAndroidBitmap()

    /** Whether the picture changes over the next moments. */
    private fun moves(): Boolean {
        val first = picture()
        return listOf(230L, 170L).any {
            run(it)
            !picture().sameAs(first)
        }
    }

    private fun animationScale(value: Float) {
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, value)
        resolver.notifyChange(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), null)
    }

    // review M19 M3
    @Test fun removeAnimationsStopsEveryMovingPictureWhileTheScreenStays() {
        animationScale(1f)
        val setting = AnimationsSetting(resolver).apply { start() }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalAnimationsEnabled provides setting.enabled) {
                FloveTheme {
                    Box(Modifier.width(320.dp).testTag(PICTURE).background(FloveTheme.colors.bg), Alignment.Center) {
                        pictures[shown].second()
                    }
                }
            }
        }
        pictures.forEachIndexed { index, (name, _) ->
            animationScale(1f)
            shown = index
            run(SETTLE)
            assertTrue("$name moves", moves())

            animationScale(0f)
            run(SETTLE)
            assertFalse(setting.enabled)
            // the still picture is drawn with the next frame
            picture()
            run(SETTLE)
            assertFalse("$name stands still", moves())

            animationScale(1f)
            run(SETTLE)
            assertTrue("$name moves again", moves())
        }
        setting.stop()
    }

    // review M19 M2
    @Test fun theHeartbeatNeverRecomposesAndRestsOffScreen() {
        animationScale(1f)
        val scroll = ScrollState(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            FloveTheme {
                Column(Modifier.height(200.dp).verticalScroll(scroll)) {
                    BigLoveButton("love", {}, Modifier.padding(16.dp))
                    Spacer(Modifier.height(600.dp))
                }
            }
        }
        val width = {
            rule
                .onNodeWithContentDescription("love")
                .fetchSemanticsNode()
                .boundsInRoot.width
        }
        val scrollBy = { by: Float ->
            rule.runOnIdle { scroll.dispatchRawDelta(by) }
            run(FRAME)
        }
        run(SETTLE)
        val changes = { Recomposer.runningRecomposers.value.sumOf { it.changeCount } }
        val before = changes()
        val widths =
            List(6) {
                run(170)
                width()
            }
        assertTrue("it beats", widths.distinct().size > 1)
        assertEquals("a beat recomposes nothing", before, changes())

        // out of sight and back: it went on from where it was, so no time passed for it
        val left = width()
        scrollBy(10_000f)
        run(OFF_SCREEN)
        scrollBy(-10_000f)
        assertEquals("it rested off screen", left, width(), CLOSE)
    }

    private companion object {
        const val PICTURE = "picture"
        const val SETTLE = 700L
        const val FRAME = 16L

        /** Not a whole number of beats, so a heart that had gone on would have another size. */
        const val OFF_SCREEN = 1_700L
        const val CLOSE = 1.5f
    }
}
