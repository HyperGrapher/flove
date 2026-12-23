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
import com.hypergrapher.flove.core.model.feed.DayRule
import com.hypergrapher.flove.core.network.CoupleSettingsPatch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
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
    /** Where the dial's lit arc starts when that is not [dayStart]: while a change waits (review M17 L5). */
    val litFrom: Int? = null,
    /** A time from noon on was picked, which is not taken (review M17 H1). */
    val lateStart: Boolean = false,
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
            val lateStart: Boolean = false,
        )

        private val saving = MutableStateFlow(Saving())
        private val oneByOne = Mutex()

        // the dial, its arc and today move on while the page stays open (review M17 L5)
        private val minutes =
            flow {
                while (true) {
                    val now = clock.now()
                    emit(now)
                    delay(MINUTE_MS - now.toEpochMilli() % MINUTE_MS)
                }
            }

        val state: StateFlow<CoupleSettingsUi> =
            combine(couples.observe(), profiles.observePartner(), saving, minutes) { snapshot, partner, saving, now ->
                val ui = snapshot?.couple?.let { show(it, now) } ?: CoupleSettingsUi()
                ui.copy(
                    partnerName = partner?.displayName.orEmpty(),
                    saving = saving.busy,
                    error = saving.error,
                    lateStart = saving.lateStart,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CoupleSettingsUi())

        private fun show(
            couple: Couple,
            now: Instant,
        ): CoupleSettingsUi {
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
                now = minuteOfDay(now, zone),
                litFrom = runningDayStart(now, rule, zone),
                otherZone = CoupleDay.zoneOf(device.timezoneId).takeIf { it != zone },
            )
        }

        /** While a change waits, today still runs from its old start, which the dial shows in the new zone. */
        private fun runningDayStart(
            now: Instant,
            rule: DayRule,
            zone: ZoneId,
        ): Int? {
            val pending = rule.pending ?: return null
            if (!now.isBefore(pending.from)) return null
            val start =
                CoupleDay
                    .today(now, rule)
                    .atStartOfDay(rule.zone)
                    .plusMinutes(rule.dayStart.toLong())
                    .toInstant()
            // a day that a change made longer than 24 hours fills the whole ring
            return if (Duration.between(start, now) >= Duration.ofDays(1)) {
                (minuteOfDay(now, zone) + 1) % MINUTES_PER_DAY
            } else {
                minuteOfDay(start, zone)
            }
        }

        private fun minuteOfDay(
            at: Instant,
            zone: ZoneId,
        ): Int = at.atZone(zone).get(ChronoField.MINUTE_OF_DAY)

        fun setTogetherSince(day: LocalDate) = save(CoupleSettingsPatch(togetherSince = day))

        /** Only from midnight to 11:59: an evening start would date the whole day with yesterday (D-285). */
        fun setDayStart(minutes: Int) {
            if (minutes >= NOON) {
                saving.value = Saving(lateStart = true)
            } else {
                save(CoupleSettingsPatch(dayStart = minutes))
            }
        }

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
            const val MINUTE_MS = 60_000L
            const val MINUTES_PER_DAY = 1_440
            const val NOON = 720
        }
    }
