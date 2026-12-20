package com.hypergrapher.flove.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.hypergrapher.flove.core.model.ActivityType

/** One colour per content type (docs/design/03-design-system.md §2), used for feed icons, tiles and chips. */
val ActivityType.color: Color
    get() =
        when (this) {
            ActivityType.Question -> Color(0xFFA78BFA)
            ActivityType.Ritual -> Color(0xFF818CF8)
            ActivityType.Mood -> Color(0xFFFBBF24)
            ActivityType.Appreciation -> Color(0xFFF472B6)
            ActivityType.Memory -> Color(0xFFE879F9)
            ActivityType.Letter -> Color(0xFFFF9A76)
            ActivityType.Game -> Color(0xFF34D399)
            ActivityType.Calendar -> Color(0xFF22D3EE)
            ActivityType.Location -> Color(0xFF60A5FA)
            ActivityType.Music -> Color(0xFF4ADE80)
            ActivityType.Nudge -> Color(0xFFE8457A)
            ActivityType.Streak -> Color(0xFFFBBF24)
        }

val ActivityType.icon: ImageVector
    get() =
        when (this) {
            ActivityType.Question -> FloveIcons.MessageCircleQuestion
            ActivityType.Ritual -> FloveIcons.MoonStar
            ActivityType.Mood -> FloveIcons.Smile
            ActivityType.Appreciation -> FloveIcons.HeartHandshake
            ActivityType.Memory -> FloveIcons.Images
            ActivityType.Letter -> FloveIcons.Mail
            ActivityType.Game -> FloveIcons.Gamepad2
            ActivityType.Calendar -> FloveIcons.CalendarHeart
            ActivityType.Location -> FloveIcons.MapPin
            ActivityType.Music -> FloveIcons.Music
            ActivityType.Nudge -> FloveIcons.HandHeart
            ActivityType.Streak -> FloveIcons.Flame
        }
