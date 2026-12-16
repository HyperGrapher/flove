package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.common.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Time in every screenshot and test: 2026-12-16 18:00 in Berlin (docs/design/10-testing.md §2). */
object FixedClock : Clock {
    val zone: ZoneId = ZoneId.of("Europe/Berlin")
    val instant: Instant = ZonedDateTime.of(2026, 12, 16, 18, 0, 0, 0, zone).toInstant()

    override fun now(): Instant = instant
}

/** A clock tests can move forward. */
class TestClock(
    var current: Instant = FixedClock.instant,
) : Clock {
    override fun now(): Instant = current
}
