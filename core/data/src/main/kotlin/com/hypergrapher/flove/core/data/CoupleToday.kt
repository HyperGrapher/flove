package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.model.feed.CoupleDay
import com.hypergrapher.flove.core.model.millisUntil
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/**
 * The couple's today: the couple day (its timezone and day start, the same rule as Home, the feed and the server), and a
 * new value when the next day starts, so "416 days together" does not go stale on an open screen (review M10 L3). It
 * emits nothing until the couple is known (the screens show no day count without one).
 */
fun CoupleRepository.coupleToday(clock: Clock): Flow<LocalDate> =
    todayOf(observe().map { it?.couple?.let { c -> CoupleDay.zoneOf(c.timezone) to c.dayStart } }, clock)

/** The couple day for a rule (zone, day start in minutes), moving on at each day start. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun todayOf(
    rule: Flow<Pair<ZoneId, Int>?>,
    clock: Clock,
): Flow<LocalDate> =
    rule
        .filterNotNull()
        .distinctUntilChanged()
        .flatMapLatest { (zone, dayStart) ->
            flow {
                while (true) {
                    val now = clock.now()
                    val today = CoupleDay.today(now, zone, dayStart)
                    emit(today)
                    val next =
                        today
                            .plusDays(1)
                            .atStartOfDay(zone)
                            .plusMinutes(dayStart.toLong())
                            .toInstant()
                    delay(millisUntil(next, now).coerceAtLeast(MIN_WAIT_MS) + GRACE_MS)
                }
            }
        }.distinctUntilChanged()

private const val MIN_WAIT_MS = 1_000L
private const val GRACE_MS = 1_000L
