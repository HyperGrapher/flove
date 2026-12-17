package com.hypergrapher.flove.core.model

import java.time.Instant
import java.time.LocalDate

/** Where the next (older) page of the feed starts: events are ordered by (createdAt, id), newest first. */
data class FeedCursor(
    val createdAt: Instant,
    val id: String,
)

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
