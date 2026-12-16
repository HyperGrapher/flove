package com.hypergrapher.flove.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.PairingCelebration
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.AvatarLink
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class HomeUiState(
    val myName: String = "",
    val partnerName: String = "",
    val myAvatar: AvatarLink? = null,
    val partnerAvatar: AvatarLink? = null,
    val togetherSince: LocalDate? = null,
    val daysTogether: Long? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        profiles: ProfileRepository,
        couples: CoupleRepository,
        private val celebration: PairingCelebration,
        private val signedUrls: SignedUrls,
        clock: Clock,
    ) : ViewModel() {
        /** Avatar links change when a path changes; the signed URL is looked up (and cached) per path. */
        private fun avatars(path: kotlinx.coroutines.flow.Flow<String?>) =
            path.distinctUntilChanged().flatMapLatest { p -> flow { emit(signedUrls.link(p)) } }

        val state: StateFlow<HomeUiState> =
            combine(
                profiles.observeMe(),
                profiles.observePartner(),
                couples.observe(),
                avatars(profiles.observeMe().map { it?.avatarPath }),
                avatars(profiles.observePartner().map { it?.avatarPath }),
            ) { me, partner, couple, myAvatar, partnerAvatar ->
                val since = couple?.couple?.togetherSince
                val today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
                HomeUiState(
                    myName = me?.displayName.orEmpty(),
                    partnerName = partner?.displayName.orEmpty(),
                    myAvatar = myAvatar,
                    partnerAvatar = partnerAvatar,
                    togetherSince = since,
                    daysTogether = since?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0) },
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

        private val _burst = MutableStateFlow(0)

        /** Counts up each time we just paired, so the hearts burst once. */
        val burst: StateFlow<Int> = _burst

        init {
            viewModelScope.launch {
                celebration.isPending.collect { pending ->
                    if (pending) {
                        _burst.update { it + 1 }
                        celebration.consume()
                    }
                }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
