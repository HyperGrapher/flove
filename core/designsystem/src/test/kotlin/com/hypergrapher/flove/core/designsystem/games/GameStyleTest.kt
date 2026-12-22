package com.hypergrapher.flove.core.designsystem.games

import androidx.compose.animation.core.LinearEasing
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.OptionIcons
import com.hypergrapher.flove.core.designsystem.keyframe
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.GameType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GameStyleTest {
    /** Content may only name icons the app can draw. */
    @Test
    fun `option icons match the list content is checked against`() {
        val allowed = File("../../content/games/option-icons.txt").readLines().filter { it.isNotBlank() }.toSet()
        assertEquals(allowed, OptionIcons.names)
        allowed.forEach { assertTrue(it, optionIcon(it).viewportWidth == 24f) }
    }

    @Test
    fun `an unknown icon falls back to a sparkle`() {
        assertSame(FloveIcons.Sparkle, optionIcon("from-the-future"))
        assertSame(FloveIcons.Sparkle, optionIcon(null))
    }

    @Test
    fun `key frames hold, ease between and clamp`() {
        val frames = arrayOf(0f to 0f, 0.5f to 10f, 0.7f to 10f, 1f to 0f)
        assertEquals(0f, keyframe(0f, LinearEasing, *frames), 0f)
        assertEquals(5f, keyframe(0.25f, LinearEasing, *frames), 0.001f)
        assertEquals(10f, keyframe(0.6f, LinearEasing, *frames), 0f)
        assertEquals(0f, keyframe(1.2f, LinearEasing, *frames), 0f)
    }

    @Test
    fun `every type has its own colour and a depth range inside the bar`() {
        assertEquals(
            GameType.entries.size,
            GameType.entries
                .map { it.color }
                .toSet()
                .size,
        )
        GameType.entries.forEach {
            assertTrue(it.depthRange.start >= 0f && it.depthRange.endInclusive <= 1f)
            assertEquals(it, GameType.fromKey(it.key))
        }
    }
}
