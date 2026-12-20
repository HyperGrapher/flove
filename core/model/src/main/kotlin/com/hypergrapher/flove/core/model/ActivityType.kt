package com.hypergrapher.flove.core.model

import kotlinx.serialization.Serializable

/** One entry per kind of content that shows up in the feed. Colours and icons live in `core:designsystem` (M01). */
@Serializable
enum class ActivityType {
    Question,
    Ritual,
    Mood,
    Appreciation,
    Memory,
    Letter,
    Game,
    Calendar,
    Location,
    Music,
    Nudge,
    Streak,
}
