package com.hypergrapher.flove.feature.feed

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.hypergrapher.flove.core.designsystem.Dot
import com.hypergrapher.flove.core.designsystem.DotTone
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.LockedStrip
import com.hypergrapher.flove.core.designsystem.Mood
import com.hypergrapher.flove.core.designsystem.TimelineRail
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.needsYouRow
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.FeedEvent
import com.hypergrapher.flove.core.model.feed.FeedActivity
import com.hypergrapher.flove.core.model.feed.FeedItem
import com.hypergrapher.flove.core.model.feed.FeedPayloads
import com.hypergrapher.flove.core.model.feed.FeedRow
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.feed.NeedsYouRules
import com.hypergrapher.flove.core.model.feed.RelativeTime
import com.hypergrapher.flove.core.model.rituals.MoodKeys
import com.hypergrapher.flove.core.ui.songs.icon
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * One row of the timeline (docs/design/05-feed.md §2, mockup 08-feed.html): the type's tile on a thin rail, a line of
 * text with the name and the question in bold, a meta line with the age and the type, and, when it waits for me, a
 * tint, a gradient edge, the locked strip and one button. [lastInDay] ends the rail.
 */
@Composable
internal fun FeedRowView(
    row: FeedRow,
    me: String,
    partner: String,
    now: Instant,
    lastInDay: Boolean,
    onOpen: () -> Unit,
    heartedNow: Boolean = false,
    onHeart: () -> Unit = {},
) {
    val s = FloveTheme.spacing
    val c = FloveTheme.colors
    val item = row.first
    val needsYou = item.needsYou
    val activity = FeedActivity.of(item.event.type, item.event.subjectType)
    val who = partner.ifBlank { stringResource(R.string.feed_partner_fallback) }
    val unread = row.hasUnread
    Box(
        Modifier
            .fillMaxWidth()
            .needsYouRow(needsYou)
            .clickable(role = Role.Button, onClick = onOpen),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(start = s.s5, end = s.s4, top = s.s3, bottom = s.s3),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconTile(item.reactionToSong?.icon ?: activity.icon, tint = activity.color)
                if (!lastInDay) {
                    TimelineRail(Modifier.padding(top = s.s2).weight(1f))
                }
            }
            Spacer(Modifier.width(s.s3))
            RowBody(row, me, who, now, Modifier.weight(1f), onOpen, heartedNow, onHeart)
        }
        if (unread) {
            Dot(Modifier.align(Alignment.TopEnd).padding(top = s.s4, end = s.s4), tone = DotTone.Rose)
        }
        Icon(
            FloveIcons.ChevronRight,
            contentDescription = null,
            tint = c.text3,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = s.s2).size(s.s4),
        )
    }
}

@Composable
private fun RowBody(
    row: FeedRow,
    me: String,
    who: String,
    now: Instant,
    modifier: Modifier,
    onOpen: () -> Unit,
    heartedNow: Boolean,
    onHeart: () -> Unit,
) {
    val s = FloveTheme.spacing
    val c = FloveTheme.colors
    val item = row.first
    val activity = FeedActivity.of(item.event.type, item.event.subjectType)
    val answerRow = item.event.type == FeedTypes.QUESTION_ANSWERED
    val ratingRow = item.event.type == FeedTypes.DAY_RATED
    val feelingRow = item.event.type == FeedTypes.FEELING_ASKED
    val eventRow = item.event.type == FeedTypes.EVENT_CREATED || item.event.type == FeedTypes.EVENT_UPDATED
    Column(modifier, verticalArrangement = Arrangement.spacedBy(s.s1)) {
        Text(
            rowText(row, me, who),
            style = FloveTheme.type.body,
            color = c.text2,
            maxLines = ROW_TEXT_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = s.s5),
        )
        Text(
            stringResource(
                R.string.feed_meta,
                relativeLabel(now, item.event.createdAt),
                stringResource(activityLabel(activity)),
            ),
            style = FloveTheme.type.caption,
            color = c.text3,
        )
        SongPreview(item.song)
        item.body?.let { body ->
            AppreciationQuote(
                body = body,
                canHeart = item.event.actorId != me,
                hearted = item.hearted || heartedNow,
                onHeart = onHeart,
            )
        }
        // The other one's "Just me" plan asks for nothing; the button says it can be looked at (D-206).
        if (item.justMe && !item.needsYou && item.event.actorId != me) {
            Spacer(Modifier.size(s.s1))
            FloveButton(
                text = stringResource(R.string.feed_action_open),
                onClick = onOpen,
                size = FloveButtonSize.Small,
                variant = FloveButtonVariant.Soft,
            )
        }
        if (item.needsYou) {
            if (answerRow || ratingRow) {
                Spacer(Modifier.size(s.s1))
                LockedStrip(
                    stringResource(if (answerRow) R.string.feed_locked_answers else R.string.feed_locked_rating, who),
                )
            }
            Spacer(Modifier.size(s.s1))
            FloveButton(
                text =
                    stringResource(
                        when {
                            answerRow -> R.string.feed_action_answer
                            ratingRow -> R.string.feed_action_rate
                            feelingRow -> R.string.feed_action_feeling
                            eventRow -> R.string.feed_action_respond
                            item.event.type == FeedTypes.GAME_TURN -> R.string.feed_action_your_turn
                            item.event.type == FeedTypes.GAME_FINISHED -> R.string.feed_action_reveal
                            item.event.type == FeedTypes.CHECKIN_DONE -> R.string.feed_action_checkin
                            else -> R.string.feed_action_open
                        },
                    ),
                onClick = onOpen,
                size = FloveButtonSize.Small,
            )
        }
    }
}

private const val ROW_TEXT_LINES = 3

/** The text of an appreciation as a quote under the row; the recipient can heart it once (review M09 M4). */
@Composable
private fun AppreciationQuote(
    body: String,
    canHeart: Boolean,
    hearted: Boolean,
    onHeart: () -> Unit,
) {
    val s = FloveTheme.spacing
    val c = FloveTheme.colors
    Column(Modifier.padding(end = s.s5), verticalArrangement = Arrangement.spacedBy(s.s2)) {
        Text(
            stringResource(R.string.feed_quote, body),
            style = FloveTheme.type.body,
            color = c.text,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(FloveTheme.radii.md))
                    .background(c.card)
                    .padding(horizontal = s.s3, vertical = s.s3),
        )
        if (canHeart) {
            if (hearted) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(s.s1),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        FloveIcons.HeartFilled,
                        contentDescription = null,
                        tint = c.rose,
                        modifier = Modifier.size(s.s4),
                    )
                    Text(stringResource(R.string.feed_hearted), style = FloveTheme.type.small, color = c.roseText)
                }
            } else {
                FloveButton(
                    text = stringResource(R.string.feed_heart_it),
                    onClick = onHeart,
                    size = FloveButtonSize.Small,
                    variant = FloveButtonVariant.Soft,
                    leadingIcon = FloveIcons.Heart,
                )
            }
        }
    }
}

/** A collapsed run is unread while any of its messages is. */
private val FeedRow.hasUnread: Boolean
    get() =
        when (this) {
            is FeedRow.Single -> item.unread
            is FeedRow.ThreadRun -> items.any { it.unread }
        }

// Private-use characters mark the bold parts inside a translated sentence: names and titles come from the data, the
// word order from the language.
private const val BOLD_OPEN = '\uE000'
private const val BOLD_CLOSE = '\uE001'

private fun mark(value: String) = "$BOLD_OPEN$value$BOLD_CLOSE"

private fun styled(
    raw: String,
    boldColor: Color,
): AnnotatedString =
    buildAnnotatedString {
        val bold = SpanStyle(fontWeight = FontWeight.Bold, color = boldColor)
        var inBold = false
        raw.forEach { ch ->
            when (ch) {
                BOLD_OPEN -> inBold = true
                BOLD_CLOSE -> inBold = false
                else -> if (inBold) withStyle(bold) { append(ch) } else append(ch)
            }
        }
    }

@Composable
private fun rowText(
    row: FeedRow,
    me: String,
    who: String,
): AnnotatedString {
    val context = LocalContext.current
    val first = row.first.event
    val mine = first.actorId == me
    val name = mark(who)
    val quoted =
        row.first.title
            ?.takeIf { it.isNotBlank() }
            ?.let(::mark)
    val named =
        when (first.type) {
            FeedTypes.MOOD_SET -> namedMoodText(context, row.first.mood, mine, name)
            FeedTypes.STREAK_MILESTONE -> streakMilestoneText(context, first)
            else -> null
        }
    val raw =
        when {
            row is FeedRow.ThreadRun -> {
                threadRunText(context, row.items.size, mine, name, quoted)
            }

            named != null -> {
                named
            }

            else -> {
                singleText(context, mine, name, quoted, row.first)
            }
        }
    return styled(raw, FloveTheme.colors.text)
}

/** "Your streak reached **7** days" for a milestone; the server sends the length in the payload. */
private fun streakMilestoneText(
    context: android.content.Context,
    event: FeedEvent,
): String? =
    FeedPayloads.daysOf(event)?.let { days ->
        context.resources.getQuantityString(R.plurals.feed_streak_milestone, days, mark(days.toString()))
    }

/** "**Deniz** is feeling tired" / "You shared: **Tired**"; null when the payload has no known mood (older events). */
private fun namedMoodText(
    context: android.content.Context,
    key: String?,
    mine: Boolean,
    name: String,
): String? {
    val mood = Mood.entries.firstOrNull { MoodKeys.fromEnumName(it.name) == key } ?: return null
    val label = mark(context.getString(mood.label))
    return if (mine) {
        context.getString(R.string.feed_mood_set_named_mine, label)
    } else {
        context.getString(mood.sentence, name)
    }
}

private fun threadRunText(
    context: android.content.Context,
    count: Int,
    mine: Boolean,
    name: String,
    quoted: String?,
): String {
    val resources = context.resources
    return when {
        mine && quoted != null -> resources.getQuantityString(R.plurals.feed_thread_run_mine, count, count, quoted)
        mine -> resources.getQuantityString(R.plurals.feed_thread_run_mine_untitled, count, count)
        quoted != null -> resources.getQuantityString(R.plurals.feed_thread_run, count, name, count, quoted)
        else -> resources.getQuantityString(R.plurals.feed_thread_run_untitled, count, name, count)
    }
}

@Suppress("CyclomaticComplexMethod") // a table: one line per type
private fun singleText(
    context: android.content.Context,
    mine: Boolean,
    name: String,
    quoted: String?,
    item: FeedItem,
): String =
    when (val type = item.event.type) {
        in FeedTypes.EVENT_EVENTS -> {
            eventText(context, mine, name, quoted, item)
        }

        FeedTypes.QUESTION_ANSWERED -> {
            when {
                mine && quoted != null -> context.getString(R.string.feed_question_answered_mine, quoted)
                mine -> context.getString(R.string.feed_question_answered_mine_untitled)
                quoted != null -> context.getString(R.string.feed_question_answered, name, quoted)
                else -> context.getString(R.string.feed_question_answered_untitled, name)
            }
        }

        in FeedTypes.LETTER_EVENTS -> {
            letterText(context, type, mine, name)
        }

        in FeedTypes.SONG_EVENTS -> {
            songText(context, mine, name, item)
        }

        in FeedTypes.GUESS_EVENTS -> {
            guessText(context, mine, name, item)
        }

        in FeedTypes.WHO_EVENTS -> {
            whoText(context, mine, name, type)
        }

        in FeedTypes.LISTEN_EVENTS -> {
            listenText(context, mine, name, type)
        }

        in FeedTypes.GAME_EVENTS -> {
            gameText(context, mine, name, quoted, item)
        }

        FeedTypes.CHECKIN_DONE, FeedTypes.DATE_IDEA_MATCH, in FeedTypes.BUCKET_EVENTS -> {
            extrasText(context, mine, name, quoted, item)
        }

        in FeedTypes.LOCATION_EVENTS -> {
            locationText(context, mine, name, quoted, item)
        }

        FeedTypes.THREAD_MESSAGE -> {
            threadMessageText(context, mine, name, quoted)
        }

        FeedTypes.QUESTIONS_COMPLETED -> {
            context.getString(R.string.feed_questions_completed)
        }

        FeedTypes.PAIRED -> {
            context.getString(R.string.feed_paired, name)
        }

        FeedTypes.PREMIUM_CHANGED -> {
            context.getString(R.string.feed_premium_changed)
        }

        FeedTypes.COUPLE_SETTINGS_CHANGED -> {
            settingsText(
                context,
                mine,
                name,
                what = NeedsYouRules.payloadField(item.event, "what"),
                minutes = NeedsYouRules.payloadField(item.event, "minutes")?.toIntOrNull(),
                timezone = NeedsYouRules.payloadField(item.event, "timezone"),
            )
        }

        FeedTypes.MEMORY_CREATED,
        FeedTypes.MEMORY_SIDE_ADDED,
        FeedTypes.MEMORY_PHOTO_ADDED,
        FeedTypes.MEMORY_SIDE_ASKED,
        -> {
            memoryText(context, type, mine, name, quoted)
        }

        else -> {
            ritualText(context, type, mine, name) ?: context.getString(R.string.feed_generic)
        }
    }

private fun threadMessageText(
    context: android.content.Context,
    mine: Boolean,
    name: String,
    quoted: String?,
): String =
    when {
        mine && quoted != null -> context.getString(R.string.feed_thread_message_mine, quoted)
        mine -> context.getString(R.string.feed_thread_message_mine_untitled)
        quoted != null -> context.getString(R.string.feed_thread_message, name, quoted)
        else -> context.getString(R.string.feed_thread_message_untitled, name)
    }

/** Rows for the M11 memories, named by the memory's title. A memory that is gone shows the generic line. */
private fun memoryText(
    context: android.content.Context,
    type: String,
    mine: Boolean,
    name: String,
    quoted: String?,
): String {
    if (quoted == null) return context.getString(R.string.feed_generic)
    return when (type) {
        FeedTypes.MEMORY_SIDE_ADDED -> {
            if (mine) {
                context.getString(R.string.feed_memory_side_added_mine, quoted)
            } else {
                context.getString(R.string.feed_memory_side_added, name, quoted)
            }
        }

        FeedTypes.MEMORY_SIDE_ASKED -> {
            if (mine) {
                context.getString(R.string.feed_memory_side_asked_mine, quoted)
            } else {
                context.getString(R.string.feed_memory_side_asked, name, quoted)
            }
        }

        FeedTypes.MEMORY_PHOTO_ADDED -> {
            if (mine) {
                context.getString(R.string.feed_memory_photo_added_mine, quoted)
            } else {
                context.getString(R.string.feed_memory_photo_added, name, quoted)
            }
        }

        else -> {
            if (mine) {
                context.getString(R.string.feed_memory_created_mine, quoted)
            } else {
                context.getString(R.string.feed_memory_created, name, quoted)
            }
        }
    }
}

/** Rows for the M14 games, named by the deck's (English) title. "Your turn" goes away once I played. */
private fun gameText(
    context: android.content.Context,
    mine: Boolean,
    name: String,
    quoted: String?,
    item: FeedItem,
): String {
    val deck = quoted ?: return context.getString(R.string.feed_generic)
    return when (item.event.type) {
        FeedTypes.GAME_TURN -> {
            when {
                mine -> context.getString(R.string.feed_game_turn_mine, deck)
                item.needsYou -> context.getString(R.string.feed_game_turn, name, deck)
                else -> context.getString(R.string.feed_game_played, name, deck)
            }
        }

        FeedTypes.GAME_FINISHED -> {
            context.getString(if (item.needsYou) R.string.feed_game_ready else R.string.feed_game_finished, deck)
        }

        FeedTypes.GAME_NUDGE -> {
            if (mine) {
                context.getString(R.string.feed_game_nudge_mine, name, deck)
            } else {
                context.getString(R.string.feed_game_nudge, name, deck)
            }
        }

        // the area only: what the wish says stays in the round
        FeedTypes.GAME_EXPERIMENT_SET -> {
            val area = NeedsYouRules.payloadField(item.event, "area_title").orEmpty()
            if (mine) {
                context.getString(R.string.feed_game_experiment_mine, area)
            } else {
                context.getString(R.string.feed_game_experiment, name, area)
            }
        }

        else -> {
            if (mine) {
                context.getString(R.string.feed_game_reaction_mine, deck)
            } else {
                context.getString(R.string.feed_game_reaction, name, deck)
            }
        }
    }
}

/**
 * Rows for the M12 letters. A row never says what the letter says: the event carries no text, and the names come from
 * the actor, so a row of mine names no one.
 */
private fun letterText(
    context: android.content.Context,
    type: String,
    mine: Boolean,
    name: String,
): String =
    when (type) {
        FeedTypes.LETTER_SEALED -> {
            if (mine) {
                context.getString(
                    R.string.feed_letter_sealed_mine,
                )
            } else {
                context.getString(R.string.feed_letter_sealed, name)
            }
        }

        FeedTypes.LETTER_DELIVERED -> {
            if (mine) {
                context.getString(
                    R.string.feed_letter_delivered_mine,
                )
            } else {
                context.getString(R.string.feed_letter_delivered, name)
            }
        }

        else -> {
            if (mine) {
                context.getString(
                    R.string.feed_letter_opened_mine,
                )
            } else {
                context.getString(R.string.feed_letter_opened, name)
            }
        }
    }

/** Rows for the M09 rituals: mood, day rating, appreciations and nudges. Null for every other type. */
private fun ritualText(
    context: android.content.Context,
    type: String,
    mine: Boolean,
    name: String,
): String? =
    when (type) {
        FeedTypes.MOOD_SET -> {
            if (mine) {
                context.getString(
                    R.string.feed_mood_set_mine,
                )
            } else {
                context.getString(R.string.feed_mood_set, name)
            }
        }

        FeedTypes.FEELING_ASKED -> {
            if (mine) {
                context.getString(R.string.feed_feeling_asked_mine, name)
            } else {
                context.getString(R.string.feed_feeling_asked, name)
            }
        }

        FeedTypes.DAY_RATED -> {
            if (mine) {
                context.getString(
                    R.string.feed_day_rated_mine,
                )
            } else {
                context.getString(R.string.feed_day_rated, name)
            }
        }

        FeedTypes.RITUAL_COMPLETED -> {
            context.getString(R.string.feed_ritual_completed)
        }

        FeedTypes.STREAK_FREEZE_USED -> {
            context.getString(R.string.feed_streak_freeze_used)
        }

        FeedTypes.STREAK_MILESTONE -> {
            context.getString(R.string.feed_streak_milestone_unknown)
        }

        FeedTypes.APPRECIATION_SENT -> {
            if (mine) {
                context.getString(R.string.feed_appreciation_sent_mine)
            } else {
                context.getString(R.string.feed_appreciation_sent, name)
            }
        }

        FeedTypes.APPRECIATION_HEARTED -> {
            if (mine) {
                context.getString(R.string.feed_appreciation_hearted_mine)
            } else {
                context.getString(R.string.feed_appreciation_hearted, name)
            }
        }

        FeedTypes.NUDGE_SENT -> {
            if (mine) {
                context.getString(
                    R.string.feed_nudge_sent_mine,
                )
            } else {
                context.getString(R.string.feed_nudge_sent, name)
            }
        }

        else -> {
            null
        }
    }

/** The label of an [ActivityType] in the row's meta line and the filter sheet. */
internal fun activityLabel(activity: ActivityType): Int =
    when (activity) {
        ActivityType.Question -> R.string.feed_activity_question
        ActivityType.Ritual -> R.string.feed_activity_ritual
        ActivityType.Mood -> R.string.feed_activity_mood
        ActivityType.Appreciation -> R.string.feed_activity_appreciation
        ActivityType.Memory -> R.string.feed_activity_memory
        ActivityType.Letter -> R.string.feed_activity_letter
        ActivityType.Game -> R.string.feed_activity_game
        ActivityType.Calendar -> R.string.feed_activity_calendar
        ActivityType.Location -> R.string.feed_activity_location
        ActivityType.Music -> R.string.feed_activity_music
        ActivityType.Nudge -> R.string.feed_activity_nudge
        ActivityType.Streak -> R.string.feed_activity_streak
    }

/** "now", "5 min", "2 h", "Yesterday 21:40", then the date: the words from resources, the clock from the phone. */
@Composable
internal fun relativeLabel(
    now: Instant,
    then: Instant,
): String {
    val context = LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val zone = ZoneId.systemDefault()
    return remember(now, then, configuration) {
        relativeText(context, RelativeTime.of(now, then, zone), zone)
    }
}

/** Resolves a [RelativeTime] to its text (unit-tested in EN and DE). */
internal fun relativeText(
    context: android.content.Context,
    time: RelativeTime,
    zone: ZoneId = ZoneId.systemDefault(),
): String =
    when (time) {
        RelativeTime.Now -> {
            context.getString(R.string.feed_time_now)
        }

        is RelativeTime.Minutes -> {
            context.getString(R.string.feed_time_minutes, time.count)
        }

        is RelativeTime.Hours -> {
            context.getString(R.string.feed_time_hours, time.count)
        }

        is RelativeTime.Yesterday -> {
            context.getString(R.string.feed_time_yesterday, clock(context, time.time, zone))
        }

        is RelativeTime.OnDate -> {
            val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
            val pattern = DateFormat.getBestDateTimePattern(locale, "EEEdMMM")
            context.getString(
                R.string.feed_time_on_date,
                time.date.format(DateTimeFormatter.ofPattern(pattern, locale)),
                clock(context, time.time, zone),
            )
        }
    }

/** The phone's 12 or 24 hour clock. */
private fun clock(
    context: android.content.Context,
    time: LocalTime,
    zone: ZoneId,
): String =
    DateFormat.getTimeFormat(context).format(
        Date.from(time.atDate(java.time.LocalDate.now(zone)).atZone(zone).toInstant()),
    )
