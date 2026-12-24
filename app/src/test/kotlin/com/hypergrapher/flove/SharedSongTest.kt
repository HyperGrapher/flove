package com.hypergrapher.flove

import android.content.Intent
import com.hypergrapher.flove.core.datastore.PendingSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** "Flove" in a music app's share menu: the text goes to [MainActivity] in Flove's own task, and nothing stays open. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SharedSongTest {
    private val text = "https://youtu.be/abcdefghijk"

    private fun share(intent: Intent) = Robolectric.buildActivity(ShareSongActivity::class.java, intent).create().get()

    @Test
    fun theLinkIsHandedOn() {
        val activity =
            share(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_TITLE, "A title"))
        val next = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, next.component?.className)
        assertTrue(next.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertEquals(PendingSong(text, "A title"), SharedSong.read(next))
        assertTrue(activity.isFinishing)
    }

    @Test
    fun anEmptyShareOpensNothing() {
        val activity = share(Intent(Intent.ACTION_SEND))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(activity.isFinishing)
        val plainStart = Intent(Intent.ACTION_MAIN).putExtra(Intent.EXTRA_TEXT, text)
        assertNull(SharedSong.read(plainStart))
    }
}
