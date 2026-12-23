package com.hypergrapher.flove.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.CoupleSettings
import com.hypergrapher.flove.core.data.DeviceSettings
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.network.CoupleSettingsPatch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoField
import javax.inject.Inject

data class CoupleSettingsUi(
    val partnerName: String = "",
    val today: LocalDate? = null,
    val togetherSince: LocalDate? = null,
    /** What counts once a waiting change has begun. */
    val dayStart: Int = 0,
    val zone: ZoneId = ZoneId.of("UTC"),
    /** When a changed rule begins; null when nothing waits. */
    val from: Instant? = null,
    /** Minutes after midnight in [zone], for the dial. */
    val now: Int = 0,
    /** This phone's zone, when it is not the couple's. */
    val otherZone: ZoneId? = null,
    val saving: Boolean = false,
    val error: FloveError? = null,
)

@HiltViewModel
class CoupleSettingsViewModel
    @Inject
    constructor(
        couples: CoupleRepository,
        profiles: ProfileRepository,
        private val settings: CoupleSettings,
        private val device: DeviceSettings,
        private val clock: Clock,
    ) : ViewModel() {
        private data class Saving(
            val busy: Boolean = false,
            val error: FloveError? = null,
        )

        private val saving = MutableStateFlow(Saving())
        private val oneByOne = Mutex()

        val state: StateFlow<CoupleSettingsUi> =
            combine(couples.observe(), profiles.observePartner(), saving) { snapshot, partner, saving ->
                val ui = snapshot?.couple?.let(::show) ?: CoupleSettingsUi()
                ui.copy(partnerName = partner?.displayName.orEmpty(), saving = saving.busy, error = saving.error)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CoupleSettingsUi())

        private fun show(couple: Couple): CoupleSettingsUi {
            val now = clock.now()
            val rule = couple.dayRule
            // a change that has begun is simply the rule, even before the server has tidied up
            val pending = rule.pending
            val zone = pending?.zone ?: rule.zone
            return CoupleSettingsUi(
                today = CoupleDay.today(now, rule),
                togetherSince = couple.togetherSince,
                dayStart = pending?.dayStart ?: rule.dayStart,
                zone = zone,
                from = pending?.from?.takeIf(now::isBefore),
                now = now.atZone(zone).get(ChronoField.MINUTE_OF_DAY),
                otherZone = CoupleDay.zoneOf(device.timezoneId).takeIf { it != zone },
            )
        }

        fun setTogetherSince(day: LocalDate) = save(CoupleSettingsPatch(togetherSince = day))

        fun setDayStart(minutes: Int) = save(CoupleSettingsPatch(dayStart = minutes))

        fun usePhoneZone() = save(CoupleSettingsPatch(timezone = device.timezoneId))

        /** One after the other: a change made while the last one is still being saved is not lost. */
        private fun save(patch: CoupleSettingsPatch) {
            viewModelScope.launch {
                oneByOne.withLock {
                    saving.value = Saving(busy = true)
                    saving.value = Saving(error = (settings.save(patch) as? Outcome.Failure)?.error)
                }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
