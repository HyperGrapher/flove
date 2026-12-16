package com.hypergrapher.flove.core.common

import java.time.Instant

/** Time source, so tests can fix "now". The server decides "today"; this is only for local display. */
fun interface Clock {
    fun now(): Instant
}

object SystemClock : Clock {
    override fun now(): Instant = Instant.now()
}
