package com.hypergrapher.flove.feature.us

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.ExtrasRepository
import com.hypergrapher.flove.core.data.LettersRepository
import com.hypergrapher.flove.core.data.LocationRepository
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.data.StreakRepository
import com.hypergrapher.flove.core.data.coupleToday
import com.hypergrapher.flove.core.model.AvatarLink
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.location.SharingState
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.core.model.streak.CoupleStats
import com.hypergrapher.flove.core.model.streak.StreakState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/** Everything the Us tab shows: the couple, the shared streak, the counts, the newest note and the premium state. */
data class UsUiState(
    val myId: String? = null,
    val myName: String = "",
    val partnerName: String = "",
    val myAvatar: AvatarLink? = null,
    val partnerAvatar: AvatarLink? = null,
    val togetherSince: LocalDate? = null,
    val daysTogether: Long? = null,
    val today: LocalDate? = null,
    val streak: StreakState? = null,
    val stats: CoupleStats? = null,
    /** The newest note the partner wrote me: the card on the Us tab. */
    val latestNote: Appreciation? = null,
    /** What fills our cups, and the ways by their names; null until fetched once. */
    val extras: ExtrasState? = null,
    val premium: Boolean = false,
    /** Letters to me that are due and not opened yet (the Letters tile). */
    val lettersReady: Int = 0,
    /** Letters to me still sealed (the Letters tile when none is ready). */
    val lettersSealed: Int = 0,
    /** Where we both stand with sharing locations (the Location tile, M20). */
    val sharing: SharingState = SharingState.Off,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UsViewModel
    @Inject
    constructor(
        profiles: ProfileRepository,
        private val couples: CoupleRepository,
        private val signedUrls: SignedUrls,
        private val streak: StreakRepository,
        private val rituals: RitualsRepository,
        private val letters: LettersRepository,
        private val extras: ExtrasRepository,
        premium: PremiumRepository,
        private val location: LocationRepository,
        private val clock: Clock,
    ) : ViewModel() {
        /** Avatar links change when a path changes; the signed URL is looked up (and cached) per path. */
        private fun avatars(path: Flow<String?>) =
            path.distinctUntilChanged().flatMapLatest { p -> flow { emit(signedUrls.link(p)) } }

        private val couple =
            combine(
                profiles.observeMe(),
                profiles.observePartner(),
                couples.observe(),
                avatars(profiles.observeMe().map { it?.avatarPath }),
                avatars(profiles.observePartner().map { it?.avatarPath }),
            ) { me, partner, couple, myAvatar, partnerAvatar ->
                UsUiState(
                    myId = me?.id,
                    myName = me?.displayName.orEmpty(),
                    partnerName = partner?.displayName.orEmpty(),
                    myAvatar = myAvatar,
                    partnerAvatar = partnerAvatar,
                    togetherSince = couple?.couple?.togetherSince,
                )
            }

        /** The counts of letters to me: ready to open, and still sealed. */
        private val letterCounts: Flow<Pair<Int, Int>> =
            combine(letters.letters, profiles.observeMe()) { all, me ->
                val mine = all.filter { it.toUser == me?.id }
                mine.count { it.isReady } to mine.count { it.isWaiting }
            }

        // review M10 L3: the couple day, recomputed when the day starts (the same rule as Home)
        private val coupleWithDay =
            combine(
                couple,
                couples.coupleToday(clock).map<LocalDate, LocalDate?> { it }.onStart { emit(null) },
            ) { base, today ->
                base.copy(
                    today = today,
                    daysTogether =
                        if (today ==
                            null
                        ) {
                            null
                        } else {
                            base.togetherSince?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0) }
                        },
                )
            }

        private val coupleWithLetters =
            combine(coupleWithDay, letterCounts) { base, counts ->
                base.copy(lettersReady = counts.first, lettersSealed = counts.second)
            }

        val state: StateFlow<UsUiState> =
            combine(
                coupleWithLetters,
                streak.streak,
                streak.stats,
                rituals.jar,
                combine(premium.state, extras.state, location.state, ::Triple),
            ) { base, streakState, stats, jar, (prem, more, where) ->
                base.copy(
                    streak = streakState,
                    stats = stats,
                    latestNote = jar?.firstOrNull { it.toUser == base.myId },
                    premium = prem.isPremium,
                    extras = more,
                    sharing = where?.sharing ?: SharingState.Off,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UsUiState())

        /** The Us tab came to the foreground: the streak, the counts and the newest notes are fetched again. */
        fun onStart() {
            viewModelScope.launch {
                streak.refresh()
                rituals.refreshJar()
                letters.refresh()
                extras.refresh()
                location.refresh()
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
