package com.hypergrapher.flove.feature.premium

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.PremiumState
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

data class PremiumUiState(
    val premium: PremiumState = PremiumState.Free,
    val partnerName: String = "",
    /** The server accepted this account as a tester: the test premium link shows. */
    val isTester: Boolean = false,
    val busy: Boolean = false,
    val error: FloveError? = null,
)

@HiltViewModel
class PremiumViewModel
    @Inject
    constructor(
        private val premium: PremiumRepository,
        profiles: ProfileRepository,
    ) : ViewModel() {
        private val local = MutableStateFlow(Local())

        private data class Local(
            val isTester: Boolean = false,
            val busy: Boolean = false,
            val error: FloveError? = null,
        )

        val state: StateFlow<PremiumUiState> =
            combine(premium.state, profiles.observePartner(), local) { state, partner, local ->
                PremiumUiState(state, partner?.displayName.orEmpty(), local.isTester, local.busy, local.error)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PremiumUiState())

        init {
            viewModelScope.launch {
                val tester = premium.canUseTestPremium()
                local.update { it.copy(isTester = tester) }
            }
        }

        /** The tester link: switches test premium on or off for both of us. */
        fun setTestPremium(enabled: Boolean) {
            if (local.value.busy) return
            local.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                val result = premium.setTestPremium(enabled)
                local.update { it.copy(busy = false, error = (result as? Outcome.Failure)?.error) }
            }
        }

        fun dismissError() = local.update { it.copy(error = null) }
    }
