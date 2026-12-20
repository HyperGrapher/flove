package com.hypergrapher.flove.feature.us

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.data.StreakRepository
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.core.model.streak.CoupleStats
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The Jar: the notes of the couple, newest first, with who they are from and to. */
data class JarUiState(
    val myId: String? = null,
    val partnerName: String = "",
    /** Null until the first fetch: the grid shows a placeholder, not "empty". */
    val notes: List<Appreciation>? = null,
    val notesInJar: Int = 0,
    val premium: Boolean = false,
)

/** What a heart came back as, for the toast. */
enum class HeartFeedback { Failed, }

@HiltViewModel
class JarViewModel
    @Inject
    constructor(
        profiles: ProfileRepository,
        private val rituals: RitualsRepository,
        private val streak: StreakRepository,
        premium: PremiumRepository,
    ) : ViewModel() {
        private val people =
            combine(profiles.observeMe(), profiles.observePartner()) { me, partner ->
                me?.id to partner?.displayName.orEmpty()
            }

        val state: StateFlow<JarUiState> =
            combine(people, rituals.jar, streak.stats, premium.state) { (myId, partner), notes, stats, prem ->
                JarUiState(
                    myId = myId,
                    partnerName = partner,
                    notes = notes,
                    notesInJar = stats?.notesInJar ?: notes?.size ?: 0,
                    premium = prem.isPremium,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), JarUiState())

        private val feedback = MutableSharedFlow<HeartFeedback>(extraBufferCapacity = 1)

        /** One item per heart that did not go through; the toast reacts to it. */
        val heartFeedback: SharedFlow<HeartFeedback> = feedback.asSharedFlow()

        /** The Jar came to the foreground: the notes are fetched again. */
        fun onStart() {
            viewModelScope.launch { rituals.refreshJar() }
        }

        /** Hearts a note I received (the server refuses the others); the heart shows once the Jar is fetched again. */
        fun heart(note: Appreciation) {
            // review M10 L7: a quick second tap on the same note does not send a second call
            if (!hearting.add(note.id)) return
            viewModelScope.launch {
                try {
                    if (rituals.heartAppreciation(note.id) is Outcome.Failure) feedback.emit(HeartFeedback.Failed)
                } finally {
                    hearting.remove(note.id)
                }
            }
        }

        private val hearting = mutableSetOf<String>()

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
