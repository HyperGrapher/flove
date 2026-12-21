package com.hypergrapher.flove.feature.memories

import android.net.Uri
import com.hypergrapher.flove.core.model.memories.FREE_PHOTO_LIMIT
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.PREMIUM_PHOTO_LIMIT
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The photo allowance of the editor: free 10, premium 30; saved and picked photos both count. */
@RunWith(RobolectricTestRunner::class)
class MemoryEditorStateTest {
    private fun photos(count: Int): List<MemoryPhoto> =
        (0 until count).map { MemoryPhoto("p$it", "m1", "couple1/memories/m1/$it.webp", 800, 600, it) }

    private fun picked(count: Int): List<Uri> = (0 until count).map { Uri.parse("content://photos/$it") }

    @Test
    fun aFreeMemoryMayHoldTenPhotos() {
        val state = MemoryEditorState(existing = photos(4), picked = picked(2))
        assertEquals(FREE_PHOTO_LIMIT, state.limit)
        assertEquals(4, state.remaining)
    }

    @Test
    fun theLimitIsReachedExactlyAtTheAllowance() {
        assertEquals(0, MemoryEditorState(existing = photos(7), picked = picked(3)).remaining)
    }

    @Test
    fun aPremiumMemoryMayHoldThirtyPhotos() {
        val state = MemoryEditorState(existing = photos(10), premium = true)
        assertEquals(PREMIUM_PHOTO_LIMIT, state.limit)
        assertEquals(20, state.remaining)
    }

    @Test
    fun remainingNeverGoesNegative() {
        assertEquals(0, MemoryEditorState(existing = photos(12)).remaining)
    }
}
