package com.hypergrapher.flove.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.model.location.GeoMath
import com.hypergrapher.flove.core.model.location.SharingState
import com.hypergrapher.flove.core.model.location.Together
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the map card on Home knows: where we both stand, and how far apart we are when both spots are known. */
data class MapCardUi(
    val premium: Boolean = false,
    val sharing: SharingState = SharingState.Off,
    val apartM: Double? = null,
) {
    /** We both said yes, so the card opens the map; before that it opens the page where we say it. */
    val opensMap: Boolean get() = premium && sharing.bothSaidYes
}

/** Home's door to the map (D-336). */
@HiltViewModel
class MapCardViewModel
    @Inject
    constructor(
        premium: PremiumRepository,
        private val location: LocationRepository,
        private val clock: Clock,
    ) : ViewModel() {
        /** Null until the phone has looked, so the card doesn't change its words while Home opens. */
        val state: StateFlow<MapCardUi?> =
            combine(premium.state, location.state) { prem, where ->
                // an old spot says nothing about today: the map tells since when, this card stays quiet
                val oldest = clock.now().minus(Together.KNOWN)
                val mine = where?.me?.position?.takeIf { it.updatedAt.isAfter(oldest) }
                val theirs = where?.partner?.position?.takeIf { it.updatedAt.isAfter(oldest) }
                MapCardUi(
                    premium = prem.isPremium,
                    sharing = where?.sharing ?: SharingState.Off,
                    apartM = if (mine != null && theirs != null) GeoMath.metres(mine.point, theirs.point) else null,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        fun onStart() {
            viewModelScope.launch { location.refresh() }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
