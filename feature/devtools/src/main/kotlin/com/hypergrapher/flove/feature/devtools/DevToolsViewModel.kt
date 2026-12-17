package com.hypergrapher.flove.feature.devtools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.PushRepository
import com.hypergrapher.flove.core.model.PremiumState
import com.hypergrapher.flove.core.network.FloveBackendConfig
import com.hypergrapher.flove.core.notifications.PushTokenStatus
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
    /** Whether this build has push configured at all. */
    val pushConfigured: Boolean = false,
    /** Null while unknown; true when this phone has a Firebase token. */
    val pushToken: Boolean? = null,
    /** Devices the last test push reached; null before a test was sent. */
    val testPushDevices: Int? = null,
    /** Devices the server has for this account (`push_tokens`); null while unknown. */
    val serverDevices: Int? = null,
)

private data class PushInfo(
    val token: Boolean? = null,
    val devices: Int? = null,
    val serverDevices: Int? = null,
)

@HiltViewModel
class DevToolsViewModel
    @Inject
    constructor(
        private val premium: PremiumRepository,
        config: FloveBackendConfig,
        private val push: PushRepository,
        private val tokens: PushTokenStatus,
    ) : ViewModel() {
        private val local = MutableStateFlow(Pair(false, null as FloveError?))
        private val pushInfo = MutableStateFlow(PushInfo())
        private val host =
            runCatching {
                java.net
                    .URI(config.url)
                    .host
                    .orEmpty()
            }.getOrDefault("")

        val state: StateFlow<DevToolsUiState> =
            combine(premium.state, local, pushInfo) { state, (busy, error), info ->
                DevToolsUiState(
                    premium = state,
                    busy = busy,
                    error = error,
                    backendHost = host,
                    pushConfigured = tokens.configured,
                    pushToken = info.token,
                    testPushDevices = info.devices,
                    serverDevices = info.serverDevices,
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                DevToolsUiState(backendHost = host, pushConfigured = tokens.configured),
            )

        init {
            viewModelScope.launch {
                val token = tokens.hasToken()
                val devices = (push.registeredDevices() as? Outcome.Success)?.value
                pushInfo.update { it.copy(token = token, serverDevices = devices) }
            }
        }

        /** Sends a test push to this account's own devices; the result shows as a count (0 = none registered). */
        fun sendTestPush() {
            viewModelScope.launch {
                when (val result = push.sendTestPush()) {
                    is Outcome.Success -> pushInfo.update { it.copy(devices = result.value) }
                    is Outcome.Failure -> local.update { it.first to result.error }
                }
            }
        }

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
