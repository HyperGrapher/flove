package com.hypergrapher.flove.feature.letters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.LettersRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterSections
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** The two lists of the letters screen: what my partner sent me, and what I sent. */
enum class LettersTab { ForYou, FromYou }

/**
 * What the letters screen shows. [loaded] is false until the first list arrives, so the screen shows nothing rather
 * than "no letters". [now] ticks every minute so the countdowns stay current.
 */
data class LettersUiState(
    val loaded: Boolean = false,
    val myId: String? = null,
    val partnerName: String = "",
    val tab: LettersTab = LettersTab.ForYou,
    val forYou: List<Letter> = emptyList(),
    val fromYou: List<Letter> = emptyList(),
    val now: Instant = Instant.EPOCH,
)

@HiltViewModel
class LettersViewModel
    @Inject
    constructor(
        private val letters: LettersRepository,
        profiles: ProfileRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val tab = MutableStateFlow(LettersTab.ForYou)

        private val minutes: Flow<Instant> =
            flow {
                while (true) {
                    emit(clock.now())
                    delay(TICK_MILLIS)
                }
            }

        private data class People(
            val myId: String?,
            val partnerName: String,
        )

        private val people: Flow<People> =
            combine(profiles.observeMe(), profiles.observePartner()) { me, partner ->
                People(me?.id, partner?.displayName.orEmpty())
            }

        val state: StateFlow<LettersUiState> =
            combine(letters.letters, letters.loaded, people, tab, minutes) { all, loaded, who, shown, now ->
                val me = who.myId
                LettersUiState(
                    loaded = loaded,
                    myId = me,
                    partnerName = who.partnerName,
                    tab = shown,
                    forYou = if (me == null) emptyList() else LetterSections.forYou(all, me),
                    fromYou = if (me == null) emptyList() else LetterSections.fromYou(all, me),
                    now = now,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LettersUiState())

        /** The letters screen came to the foreground: the list is fetched again. */
        fun onStart() {
            viewModelScope.launch { letters.refresh() }
        }

        /** Deletes a draft from its card (M8); the list follows the repository. */
        fun onDeleteDraft(letterId: String) {
            viewModelScope.launch { letters.deleteDraft(letterId) }
        }

        fun selectTab(selected: LettersTab) {
            tab.value = selected
        }

        private companion object {
            const val TICK_MILLIS = 60_000L
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
