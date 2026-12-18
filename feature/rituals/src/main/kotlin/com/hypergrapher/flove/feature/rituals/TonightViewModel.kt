package com.hypergrapher.flove.feature.rituals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.designsystem.Mood
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.rituals.MoodKeys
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
    val mood: Mood? = null,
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
    val mood: Mood? = null,
    val rating: Int? = null,
    val line: String? = null,
    val saving: Boolean = false,
    val error: FloveError? = null,
)

/** The mood a stored key names; the keys are the server's (`miss_you`), the enum names are Kotlin's. */
fun moodOfKey(key: String?): Mood? = key?.let { k -> Mood.entries.firstOrNull { MoodKeys.fromEnumName(it.name) == k } }

@HiltViewModel
class TonightViewModel
    @Inject
    constructor(
        private val rituals: RitualsRepository,
        profiles: ProfileRepository,
        couples: CoupleRepository,
    ) : ViewModel() {
        private val draft = MutableStateFlow(Draft())
        private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** Emits once after each successful save, so the screen can confirm it (review M09 L3). */
        val saved: SharedFlow<Unit> = _saved.asSharedFlow()

        val state: StateFlow<TonightUi> =
            combine(
                rituals.tonight,
                profiles.observePartner(),
                couples.observe(),
                draft,
            ) { tonight, partner, couple, d ->
                val mine = tonight?.myRating
                val c = couple?.couple
                val todaysMood =
                    c?.let { tonight?.moodOfToday(CoupleDay.zoneOf(it.timezone), it.dayStart) } ?: mine?.mood
                TonightUi(
                    partnerName = partner?.displayName.orEmpty(),
                    state = tonight,
                    mood = d.mood ?: moodOfKey(todaysMood),
                    rating = d.rating ?: mine?.rating,
                    line = d.line ?: mine?.line.orEmpty(),
                    saving = d.saving,
                    error = d.error,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TonightUi())

        init {
            viewModelScope.launch { rituals.refreshUnlessFresh() }
        }

        fun selectMood(mood: Mood) {
            if (state.value.locked) return
            draft.update { it.copy(mood = mood) }
        }

        fun selectRating(rating: Int) {
            if (state.value.locked) return
            draft.update { it.copy(rating = rating) }
        }

        fun setLine(text: String) {
            if (state.value.locked) return
            draft.update { it.copy(line = text.take(RitualLimits.LINE_MAX)) }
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
                        mood = ui.mood?.let { MoodKeys.fromEnumName(it.name) },
                    )
                draft.update { it.copy(saving = false, error = (result as? Outcome.Failure)?.error) }
                if (result is Outcome.Success) _saved.tryEmit(Unit)
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
