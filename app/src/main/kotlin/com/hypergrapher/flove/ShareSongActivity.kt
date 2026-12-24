package com.hypergrapher.flove

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.hypergrapher.flove.core.datastore.PendingSong

/**
 * "Flove" in the share menu of a music app. It shows nothing: it hands the text to [MainActivity] in Flove's own task
 * and is gone, so sharing never opens a second Flove inside the music app, and Back leads back there.
 */
class ShareSongActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SharedSong.read(intent)?.let { song ->
            startActivity(
                SharedSong
                    .write(Intent(this, MainActivity::class.java), song)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
        finish()
    }
}

/** A shared song inside an intent, on its way in and on to [MainActivity]. */
internal object SharedSong {
    private const val ACTION = "com.hypergrapher.flove.SHARE_SONG"

    /** The server reads no more than this. */
    private const val TEXT_MAX = 2_000
    private const val SUBJECT_MAX = 200

    /** The text of a share menu's intent; null for anything else. */
    fun read(intent: Intent?): PendingSong? =
        intent?.takeIf { it.action == Intent.ACTION_SEND || it.action == ACTION }?.let { shared ->
            val text = shared.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.take(TEXT_MAX)
            val subject =
                (shared.getStringExtra(Intent.EXTRA_SUBJECT) ?: shared.getStringExtra(Intent.EXTRA_TITLE))
                    ?.take(SUBJECT_MAX)
            text?.takeIf { it.isNotBlank() }?.let { PendingSong(it, subject) }
        }

    fun write(
        intent: Intent,
        song: PendingSong,
    ): Intent =
        intent
            .setAction(ACTION)
            .putExtra(Intent.EXTRA_TEXT, song.text)
            .putExtra(Intent.EXTRA_SUBJECT, song.subject)
}
