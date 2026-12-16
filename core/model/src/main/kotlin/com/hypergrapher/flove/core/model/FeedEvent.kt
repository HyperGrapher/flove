package com.hypergrapher.flove.core.model

import java.time.Instant
import java.time.LocalDate

/** One row of the change signal (docs/design/05-feed.md). [payloadJson] is small and never holds secrets. */
data class FeedEvent(
    val id: String,
    val coupleId: String,
    val actorId: String?,
    val type: String,
    val subjectType: String?,
    val subjectId: String?,
    val day: LocalDate,
    val payloadJson: String,
    val silent: Boolean,
    val createdAt: Instant,
)
