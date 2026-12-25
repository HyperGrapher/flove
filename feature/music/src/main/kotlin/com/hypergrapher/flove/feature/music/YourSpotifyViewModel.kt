package com.hypergrapher.flove.feature.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.AccountWork
import com.hypergrapher.flove.core.data.SongsRepository
import com.hypergrapher.flove.core.data.SpotifyAccountRepository
import com.hypergrapher.flove.core.designsystem.SongArt
import com.hypergrapher.flove.core.model.music.MusicAccount
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.music.SpotifyPart
import com.hypergrapher.flove.core.ui.songs.art
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class YourSpotifyUi(
    /** Null until the server answered. */
    val account: MusicAccount? = null,
    val work: AccountWork = AccountWork(),
    val partner: String = "",
    /** The newest covers of Our songs, for the playlist. */
    val covers: List<SongArt> = emptyList(),
    val offline: Boolean = false,
) {
    /** What a switch shows: where it is going while it moves. */
    fun isOn(part: SpotifyPart): Boolean = if (work.busy && work.part == part) work.on else account?.isOn(part) == true

    /** Without a working account a switch leads to Spotify first, and only an account that broke is held back. */
    val broken: Boolean get() = account?.connected == true && !account.works
}

/** Settings, Music, "Your Spotify" (docs/design/14-music.md 7). */
@HiltViewModel
class YourSpotifyViewModel
    @Inject
    constructor(
        private val accounts: SpotifyAccountRepository,
        songs: SongsRepository,
        people: SongPeopleSource,
    ) : ViewModel() {
        private val offline = MutableStateFlow(false)
        private val openPage = MutableStateFlow<String?>(null)

        /** The page of Spotify that has to open now. */
        val page: StateFlow<String?> = openPage.asStateFlow()

        val state: StateFlow<YourSpotifyUi> =
            combine(accounts.account, accounts.work, people.people, songs.songs, offline) { mine, work, who, all, off ->
                YourSpotifyUi(
                    account = mine,
                    work = work,
                    partner = who.partnerName,
                    covers = all.filter { it.ref.service != SongService.Hum }.take(COVERS).map { it.art },
                    offline = off && mine == null,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), YourSpotifyUi())

        fun onStart() {
            viewModelScope.launch { offline.value = accounts.refresh() is Outcome.Failure }
        }

        /** Spotify is asked for each part when it is first turned on, and never again for one it allowed. */
        fun turn(
            part: SpotifyPart,
            on: Boolean,
        ) {
            if (accounts.work.value.busy) return
            if (on && !accounts.canTurnOn(part)) signIn(part) else viewModelScope.launch { accounts.turn(part, on) }
        }

        fun again() = signIn(null)

        private fun signIn(part: SpotifyPart?) {
            viewModelScope.launch { openPage.value = accounts.signInPage(part) }
        }

        fun pageOpened() {
            openPage.value = null
        }

        fun disconnect() {
            viewModelScope.launch { accounts.disconnect() }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val COVERS = 4
        }
    }
