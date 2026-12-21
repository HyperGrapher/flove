package com.hypergrapher.flove.feature.rituals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.model.rituals.RitualLimits
import com.hypergrapher.flove.core.model.rituals.TonightState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What Tonight shows. The draft fields are null until I touch them, so the saved rating shows until I change it. */
data class TonightUi(
    val partnerName: String = "",
    val state: TonightState? = null,
    val rating: Int? = null,
    val line: String = "",
    val saving: Boolean = false,
    val error: FloveError? = null,
) {
    /** Both rated: the day is shared and nothing about today can change (the server refuses it too). */
    val locked: Boolean get() = state?.revealed == true

    val canSave: Boolean get() = rating != null && !locked && !saving
}

private data class Draft(
    val rating: Int? = null,
    val line: String? = null,
    val saving: Boolean = false,
    val error: FloveError? = null,
)

@HiltViewModel
class TonightViewModel
    @Inject
    constructor(
        private val handle: SavedStateHandle,
        private val rituals: RitualsRepository,
        profiles: ProfileRepository,
    ) : ViewModel() {
        // The rating and the line live in the saved state too, so the app being stopped does not lose them (C1)
        private val draft = MutableStateFlow(Draft(rating = handle[KEY_RATING], line = handle[KEY_LINE]))
        private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** Emits once after each successful save, so the screen can confirm it (review M09 L3). */
        val saved: SharedFlow<Unit> = _saved.asSharedFlow()

        val state: StateFlow<TonightUi> =
            combine(
                rituals.tonight,
                profiles.observePartner(),
                draft,
            ) { tonight, partner, d ->
                val mine = tonight?.myRating
                TonightUi(
                    partnerName = partner?.displayName.orEmpty(),
                    state = tonight,
                    rating = d.rating ?: mine?.rating,
                    line = d.line ?: mine?.line.orEmpty(),
                    saving = d.saving,
                    error = d.error,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TonightUi())

        init {
            viewModelScope.launch { rituals.refreshUnlessFresh() }
        }

        fun selectRating(rating: Int) {
            if (state.value.locked) return
            draft.update { it.copy(rating = rating) }
            handle[KEY_RATING] = rating
        }

        fun setLine(text: String) {
            if (state.value.locked) return
            val line = text.take(RitualLimits.LINE_MAX)
            draft.update { it.copy(line = line) }
            handle[KEY_LINE] = line
        }

        /** A starter ("The best part was…") goes on a new line of its own, after what is written. */
        fun addStarter(text: String) {
            val current = state.value.line.trimEnd()
            setLine(if (current.isEmpty()) text else "$current\n$text")
        }

        fun save() {
            val ui = state.value
            val rating = ui.rating ?: return
            if (!ui.canSave) return
            viewModelScope.launch {
                draft.update { it.copy(saving = true, error = null) }
                val result =
                    rituals.rate(
                        rating = rating,
                        line = ui.line.trim().ifEmpty { null },
                    )
                draft.update { it.copy(saving = false, error = (result as? Outcome.Failure)?.error) }
                if (result is Outcome.Success) _saved.tryEmit(Unit)
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val KEY_RATING = "rating"
            const val KEY_LINE = "line"
        }
    }
