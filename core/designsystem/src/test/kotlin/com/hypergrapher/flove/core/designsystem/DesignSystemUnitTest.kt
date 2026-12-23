package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.hypergrapher.flove.core.model.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignSystemUnitTest {
    @Test fun `window is compact below 380 dp wide`() {
        assertTrue(windowClassFor(widthDp = 360, heightDp = 800).compact)
        assertFalse(windowClassFor(widthDp = 380, heightDp = 800).compact)
    }

    @Test fun `window is compact below 700 dp high`() {
        assertTrue(windowClassFor(widthDp = 411, heightDp = 640).compact)
        assertFalse(windowClassFor(widthDp = 411, heightDp = 700).compact)
    }

    @Test fun `s7 edge and a modern phone`() {
        assertTrue(windowClassFor(360, 640).compact)
        assertFalse(windowClassFor(411, 891).compact)
    }

    @Test fun `rating words map one to five`() {
        assertEquals(R.string.rating_1, ratingWord(1))
        assertEquals(R.string.rating_3, ratingWord(3))
        assertEquals(R.string.rating_5, ratingWord(5))
    }

    @Test fun `no word for rating zero or out of range`() {
        assertNull(ratingWord(0))
        assertNull(ratingWord(6))
    }

    @Test fun `compact type is smaller for hero and title only`() {
        val normal = FloveTypography()
        val compact = FloveTypography.compact()
        assertTrue(compact.hero.fontSize < normal.hero.fontSize)
        assertTrue(compact.title.fontSize < normal.title.fontSize)
        assertEquals(normal.body.fontSize, compact.body.fontSize)
    }

    // review design polish L6: small text on a leaf, over the card and the strongest part of its glow
    @Test fun `the month of a date leaf is readable in every event colour`() {
        val c = FloveColors()
        listOf(c.rose, c.amber, c.peach, ActivityType.Calendar.color).forEach { color ->
            val under = color.copy(alpha = 0.26f).compositeOver(c.card2)
            val contrast = (c.textTint(color).luminance() + 0.05f) / (under.luminance() + 0.05f)
            assertTrue("$color has $contrast", contrast >= 4.5f)
        }
    }

    @Test fun `there are twelve moods`() = assertEquals(12, Mood.entries.size)
}
