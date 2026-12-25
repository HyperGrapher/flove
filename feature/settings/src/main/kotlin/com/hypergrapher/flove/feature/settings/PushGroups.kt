package com.hypergrapher.flove.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.PushTypes

/** The notification switches under headings. Every switchable type is in exactly one group (`PushGroupTest`). */
internal enum class PushGroup(
    val title: Int,
    val types: List<String>,
) {
    Questions(
        R.string.notif_settings_group_questions,
        listOf(
            PushTypes.NEW_DAY,
            PushTypes.QUESTION_ANSWERED,
            PushTypes.QUESTIONS_COMPLETED,
            PushTypes.THREAD_MESSAGE,
        ),
    ),
    Daily(
        R.string.notif_settings_group_daily,
        listOf(
            PushTypes.MOOD_SET,
            PushTypes.FEELING_ASKED,
            PushTypes.DAY_RATED,
            PushTypes.APPRECIATION_SENT,
            PushTypes.NUDGE_SENT,
        ),
    ),
    Memories(
        R.string.notif_settings_group_memories,
        listOf(
            PushTypes.MEMORY_CREATED,
            PushTypes.MEMORY_SIDE_ADDED,
            PushTypes.MEMORY_SIDE_ASKED,
            PushTypes.LETTER_SEALED,
            PushTypes.LETTER_DELIVERED,
            PushTypes.SONG_SHARED,
            PushTypes.OUR_SONG_SET,
            PushTypes.LISTEN_INVITE,
            PushTypes.LISTEN_JOINED,
        ),
    ),
    Games(
        R.string.notif_settings_group_games,
        listOf(
            PushTypes.GAME_TURN,
            PushTypes.GAME_FINISHED,
            PushTypes.GAME_NUDGE,
            PushTypes.CHECKIN_DONE,
            PushTypes.DATE_IDEA_MATCH,
            PushTypes.ROUND_SENT,
            PushTypes.ROUND_GUESSED,
            PushTypes.ROUND_JUDGED,
            PushTypes.WHO_STARTED,
            PushTypes.WHO_ANSWERED,
        ),
    ),
    Location(
        R.string.notif_settings_group_location,
        listOf(
            PushTypes.LOCATION_CONSENT_CHANGED,
            PushTypes.TRIP_STARTED,
            PushTypes.TRIP_NEAR,
            PushTypes.TRIP_ARRIVED,
            PushTypes.PLACE_ARRIVE,
            PushTypes.PLACE_LEAVE,
        ),
    ),
    Couple(
        R.string.notif_settings_group_couple,
        listOf(PushTypes.STREAK_MILESTONE, PushTypes.PAIRED, PushTypes.PREMIUM_CHANGED),
    ),
}

internal class PushLook(
    val icon: ImageVector,
    val color: Color,
)

/** The icon and colour the type has everywhere else in the app. */
@Suppress("CyclomaticComplexMethod") // a table: one line per type
@Composable
internal fun typeLook(type: String): PushLook =
    when (type) {
        PushTypes.NEW_DAY -> {
            PushLook(FloveIcons.Sparkles, ActivityType.Question.color)
        }

        PushTypes.QUESTION_ANSWERED -> {
            PushLook(FloveIcons.MessageCircleQuestion, ActivityType.Question.color)
        }

        PushTypes.QUESTIONS_COMPLETED -> {
            PushLook(FloveIcons.Eye, ActivityType.Question.color)
        }

        PushTypes.THREAD_MESSAGE -> {
            PushLook(FloveIcons.MessageCircleHeart, ActivityType.Question.color)
        }

        PushTypes.MOOD_SET, PushTypes.FEELING_ASKED -> {
            PushLook(FloveIcons.Smile, ActivityType.Mood.color)
        }

        PushTypes.DAY_RATED -> {
            PushLook(FloveIcons.Moon, ActivityType.Ritual.color)
        }

        PushTypes.APPRECIATION_SENT -> {
            PushLook(FloveIcons.Gift, ActivityType.Appreciation.color)
        }

        PushTypes.NUDGE_SENT -> {
            PushLook(FloveIcons.Heart, ActivityType.Nudge.color)
        }

        PushTypes.LETTER_SEALED -> {
            PushLook(FloveIcons.Mail, ActivityType.Letter.color)
        }

        PushTypes.LETTER_DELIVERED -> {
            PushLook(FloveIcons.MailOpen, ActivityType.Letter.color)
        }

        PushTypes.SONG_SHARED, PushTypes.OUR_SONG_SET -> {
            PushLook(FloveIcons.Music, ActivityType.Music.color)
        }

        PushTypes.ROUND_SENT, PushTypes.ROUND_GUESSED, PushTypes.ROUND_JUDGED -> {
            PushLook(
                FloveIcons.Ear,
                ActivityType.Music.color,
            )
        }

        PushTypes.LISTEN_INVITE, PushTypes.LISTEN_JOINED -> {
            PushLook(FloveIcons.Headphones, ActivityType.Music.color)
        }

        PushTypes.WHO_STARTED, PushTypes.WHO_ANSWERED -> {
            PushLook(FloveIcons.Users, ActivityType.Music.color)
        }

        PushTypes.STREAK_MILESTONE -> {
            PushLook(FloveIcons.Flame, ActivityType.Streak.color)
        }

        PushTypes.PAIRED -> {
            PushLook(FloveIcons.HeartHandshake, FloveTheme.colors.rose)
        }

        PushTypes.PREMIUM_CHANGED -> {
            PushLook(FloveIcons.Crown, FloveTheme.colors.amber)
        }

        PushTypes.CHECKIN_DONE -> {
            PushLook(FloveIcons.CalendarHeart, ActivityType.Ritual.color)
        }

        PushTypes.DATE_IDEA_MATCH -> {
            PushLook(FloveIcons.Sparkles, ActivityType.Game.color)
        }

        in PushGroup.Location.types -> {
            PushLook(FloveIcons.MapPin, ActivityType.Location.color)
        }

        in PushGroup.Memories.types -> {
            PushLook(FloveIcons.Images, ActivityType.Memory.color)
        }

        else -> {
            PushLook(FloveIcons.PartyPopper, ActivityType.Game.color)
        }
    }
