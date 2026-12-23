package com.hypergrapher.flove.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.PushRepository
import com.hypergrapher.flove.core.model.NotificationPrefs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

data class NotificationSettingsUi(
    val loaded: Boolean = false,
    val prefs: NotificationPrefs = NotificationPrefs(),
    val error: Boolean = false,
)

/** Notification settings: each change is saved at once; a failed save reloads the server's version. */
@HiltViewModel
class NotificationSettingsViewModel
    @Inject
    constructor(
        private val push: PushRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(NotificationSettingsUi())
        val state: StateFlow<NotificationSettingsUi> = _state.asStateFlow()

        init {
            refresh()
        }

        fun refresh() {
            viewModelScope.launch {
                when (val result = push.prefs()) {
                    is Outcome.Success -> _state.update { it.copy(loaded = true, prefs = result.value, error = false) }
                    is Outcome.Failure -> _state.update { it.copy(error = true) }
                }
            }
        }

        fun setType(
            type: String,
            on: Boolean,
        ) = save { it.withType(type, on) }

        /** Both minutes set, and not equal, turns quiet hours on; anything else turns them off (review M07 L5). */
        fun setQuietHours(
            start: Int?,
            end: Int?,
        ) = save {
            if (start != null && end != null && start != end) {
                it.copy(quietStart = start, quietEnd = end)
            } else {
                it.copy(quietStart = null, quietEnd = null)
            }
        }

        fun setRitualReminder(minute: Int?) = save { it.copy(ritualReminder = minute) }

        private fun save(change: (NotificationPrefs) -> NotificationPrefs) {
            val next = change(_state.value.prefs)
            _state.update { it.copy(prefs = next, error = false) }
            viewModelScope.launch {
                // One save at a time, and each sends the newest state: the server ends with the last change made,
                // even when the toggles were tapped faster than the saves finish (review M07 M4).
                saves.withLock {
                    if (push.savePrefs(_state.value.prefs) is Outcome.Failure) {
                        _state.update { it.copy(error = true) }
                        refresh()
                    }
                }
            }
        }

        private val saves = Mutex()
    }
