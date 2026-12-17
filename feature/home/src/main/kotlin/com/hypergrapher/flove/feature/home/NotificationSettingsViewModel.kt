package com.hypergrapher.flove.feature.home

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

        /** Both minutes set turns quiet hours on; null for both turns them off. */
        fun setQuietHours(
            start: Int?,
            end: Int?,
        ) = save { it.copy(quietStart = start, quietEnd = end) }

        private fun save(change: (NotificationPrefs) -> NotificationPrefs) {
            val next = change(_state.value.prefs)
            _state.update { it.copy(prefs = next, error = false) }
            viewModelScope.launch {
                if (push.savePrefs(next) is Outcome.Failure) {
                    _state.update { it.copy(error = true) }
                    refresh()
                }
            }
        }
    }
