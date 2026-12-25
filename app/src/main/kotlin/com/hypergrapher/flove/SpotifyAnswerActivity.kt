package com.hypergrapher.flove

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.hypergrapher.flove.core.data.SpotifyAccountRepository

/**
 * Spotify's sign-in page sends the browser to `flove-spotify://account` (docs/design/14-music.md 7). This shows
 * nothing: it brings Flove's own task back to the front, which closes the browser tab above it, and hands the answer
 * on.
 */
class SpotifyAnswerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val address = intent?.data
        if (address?.host == SpotifyAccountRepository.HOST) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(ACTION)
                    .putExtra(STATE, address.getQueryParameter(STATE)?.take(SHORT))
                    .putExtra(CODE, address.getQueryParameter(CODE)?.take(LONG))
                    .putExtra(ERROR, address.getQueryParameter(ERROR)?.take(SHORT))
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
            )
        }
        finish()
    }

    companion object {
        const val ACTION = "com.hypergrapher.flove.SPOTIFY_ANSWER"
        const val STATE = "state"
        const val CODE = "code"
        const val ERROR = "error"
        private const val SHORT = 200

        /** The server takes no longer code either. */
        private const val LONG = 2_000
    }
}
