package com.hypergrapher.flove.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.AppLanguage
import com.hypergrapher.flove.core.data.AppLanguages
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.PremiumRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.data.SignedUrls
import com.hypergrapher.flove.core.model.AvatarLink
import com.hypergrapher.flove.core.ui.DevToolsEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** The couple's part of Settings; null while there is no partner. */
data class CoupleUi(
    val partnerName: String,
    val partnerAvatar: AvatarLink? = null,
    val togetherSince: LocalDate? = null,
    /** Minutes after midnight, as it will count from tomorrow if it was just changed. */
    val dayStart: Int = 0,
    val zone: ZoneId = ZoneId.of("UTC"),
)

data class SettingsUiState(
    val myName: String = "",
    val myAvatar: AvatarLink? = null,
    val couple: CoupleUi? = null,
    val premium: Boolean = false,
    val language: AppLanguage = AppLanguage.System,
    /** The Developer row: tester accounts in builds that have the dev tools. */
    val developer: Boolean = false,
    val signingOut: Boolean = false,
)

private const val STOP_TIMEOUT_MS = 5_000L

@Suppress("LongParameterList") // Settings touches a bit of everything
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        profiles: ProfileRepository,
        couples: CoupleRepository,
        premium: PremiumRepository,
        private val session: SessionRepository,
        private val signedUrls: SignedUrls,
        private val languages: AppLanguages,
        private val devTools: Set<@JvmSuppressWildcards DevToolsEntry>,
    ) : ViewModel() {
        private val language = MutableStateFlow(languages.chosen)
        private val signingOut = MutableStateFlow(false)
        private val me = profiles.observeMe().distinctUntilChanged()
        private val myAvatar = me.map { it?.avatarPath }.distinctUntilChanged().map(signedUrls::link)
        private val couple =
            combine(couples.observe(), profiles.observePartner()) { snapshot, partner ->
                snapshot?.couple?.let { couple ->
                    val rule = couple.dayRule
                    CoupleUi(
                        partnerName = partner?.displayName.orEmpty(),
                        partnerAvatar = signedUrls.link(partner?.avatarPath),
                        togetherSince = couple.togetherSince,
                        dayStart = rule.pending?.dayStart ?: rule.dayStart,
                        zone = rule.pending?.zone ?: rule.zone,
                    )
                }
            }

        val state: StateFlow<SettingsUiState> =
            combine(
                combine(me, myAvatar, ::Pair),
                couple,
                premium.state,
                language,
                signingOut,
            ) { (profile, avatar), couple, premiumState, language, leaving ->
                SettingsUiState(
                    myName = profile?.displayName.orEmpty(),
                    myAvatar = avatar,
                    couple = couple,
                    premium = premiumState.isPremium,
                    language = language,
                    developer = profile?.isTester == true && devTools.isNotEmpty(),
                    signingOut = leaving,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

        /** The activity is created again in the new language; the start of it tells the server (AppStartViewModel). */
        fun chooseLanguage(chosen: AppLanguage) {
            if (chosen == language.value) return
            language.value = chosen
            languages.choose(chosen)
        }

        fun signOut() {
            if (signingOut.value) return
            signingOut.value = true
            viewModelScope.launch {
                session.signOut()
                signingOut.value = false
            }
        }

        fun openDevTools() = devTools.forEach(DevToolsEntry::open)
    }
