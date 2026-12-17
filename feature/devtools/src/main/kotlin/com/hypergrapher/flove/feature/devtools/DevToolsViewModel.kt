package com.hypergrapher.flove.feature.devtools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.model.PremiumState
import com.hypergrapher.flove.core.network.FloveBackendConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MS = 5_000L

data class DevToolsUiState(
    val premium: PremiumState = PremiumState.Free,
    /** The test premium switch is waiting for the server. */
    val busy: Boolean = false,
    val error: FloveError? = null,
    /** Host of the Supabase project (never the key), for the app info screen. */
    val backendHost: String = "",
)

@HiltViewModel
class DevToolsViewModel
    @Inject
    constructor(
        private val premium: PremiumRepository,
        config: FloveBackendConfig,
    ) : ViewModel() {
        private val local = MutableStateFlow(Pair(false, null as FloveError?))
        private val host =
            runCatching {
                java.net
                    .URI(config.url)
                    .host
                    .orEmpty()
            }.getOrDefault("")

        val state: StateFlow<DevToolsUiState> =
            combine(premium.state, local) { state, (busy, error) ->
                DevToolsUiState(state, busy, error, host)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DevToolsUiState(backendHost = host))

        /** "Test premium for our couple": the server refuses accounts that are not testers. */
        fun setTestPremium(enabled: Boolean) {
            if (local.value.first) return
            local.update { true to null }
            viewModelScope.launch {
                val result = premium.setTestPremium(enabled)
                local.update { false to (result as? Outcome.Failure)?.error }
            }
        }

        fun dismissError() = local.update { it.first to null }
    }
