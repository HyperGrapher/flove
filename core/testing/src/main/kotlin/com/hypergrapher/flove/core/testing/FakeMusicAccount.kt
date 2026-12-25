package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.model.music.CommonSongs
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.MusicAccount
import com.hypergrapher.flove.core.model.music.OurPlaylist
import com.hypergrapher.flove.core.model.music.RecentSong
import com.hypergrapher.flove.core.model.music.SpotifyPart
import com.hypergrapher.flove.core.network.AccountAnswer
import com.hypergrapher.flove.core.network.AccountState
import com.hypergrapher.flove.core.network.MusicAccountDataSource

/** The server's side of the Spotify accounts, in memory. */
class FakeMusicAccountDataSource : MusicAccountDataSource {
    var account = MusicAccount()
    var error: Throwable? = null

    /** What Spotify answers to everything until it is Ok again. */
    var state = AccountState.Ok

    /** What the next yes in the browser allows. */
    var allowed = SpotifyPart.Now.scopes.toSet()
    val connected = mutableListOf<Triple<String, String, String>>()
    var theirs: Listening? = null
    var mine: Listening? = null

    /** Every look at Spotify: true for my own song. */
    val looks = mutableListOf<Boolean>()
    var recent = emptyList<RecentSong>()
    var common = CommonSongs()

    private fun failIfSet() {
        error?.let { throw it }
    }

    override suspend fun account(): MusicAccount {
        failIfSet()
        return account
    }

    override suspend fun setSharing(
        now: Boolean?,
        taste: Boolean?,
        recent: Boolean?,
    ): MusicAccount {
        failIfSet()
        account =
            account.copy(
                showNow = now ?: account.showNow,
                shareTaste = taste ?: account.shareTaste,
                showRecent = recent ?: account.showRecent,
            )
        return account
    }

    override suspend fun disconnect() {
        failIfSet()
        account =
            MusicAccount(partnerShowsNow = account.partnerShowsNow, partnerSharesTaste = account.partnerSharesTaste)
    }

    override suspend fun connect(
        code: String,
        verifier: String,
        redirect: String,
    ): AccountState {
        failIfSet()
        connected += Triple(code, verifier, redirect)
        if (state == AccountState.Ok) {
            account = account.copy(connected = true, works = true, again = false, scopes = allowed)
        }
        return state
    }

    override suspend fun now(mine: Boolean): AccountAnswer<Listening> {
        looks += mine
        failIfSet()
        return AccountAnswer(state, if (mine) this.mine else theirs)
    }

    override suspend fun recent(): AccountAnswer<List<RecentSong>> {
        failIfSet()
        return AccountAnswer(state, recent)
    }

    override suspend fun common(): AccountAnswer<CommonSongs> {
        failIfSet()
        return AccountAnswer(state, common)
    }

    override suspend fun createPlaylist(german: Boolean): AccountState {
        failIfSet()
        if (state == AccountState.Ok) account = account.copy(playlist = OurPlaylist("playlist0001", songs = 2))
        return state
    }
}
