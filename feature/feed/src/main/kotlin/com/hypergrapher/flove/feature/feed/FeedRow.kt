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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.Dot
import com.hypergrapher.flove.core.designsystem.DotTone
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.LockedStrip
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.feed.FeedActivity
import com.hypergrapher.flove.core.model.feed.FeedRow
import com.hypergrapher.flove.core.model.feed.FeedTypes
import com.hypergrapher.flove.core.model.feed.RelativeTime
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val EdgeWidth = 3.dp
private val RailWidth = 2.dp
private const val TINT_ALPHA = 0.08f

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
) {
    val s = FloveTheme.spacing
    val c = FloveTheme.colors
    val item = row.first
    val needsYou = item.needsYou
    val activity = FeedActivity.of(item.event.type, item.event.subjectType)
    val who = partner.ifBlank { stringResource(R.string.feed_partner_fallback) }
    val edge = FloveBrushes.love
    val tint = remember(c.rose) { Brush.horizontalGradient(listOf(c.rose.copy(alpha = TINT_ALPHA), Color.Transparent)) }
    val unread = row.hasUnread
    Box(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                if (needsYou) {
                    drawRect(tint)
                    drawRect(edge, size = Size(EdgeWidth.toPx(), size.height))
                }
            }.clickable(role = Role.Button, onClick = onOpen),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(start = s.s5, end = s.s4, top = s.s3, bottom = s.s3),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconTile(activity.icon, tint = activity.color)
                if (!lastInDay) {
                    Box(
                        Modifier
                            .padding(top = s.s2)
                            .width(RailWidth)
                            .weight(1f)
                            .background(Brush.verticalGradient(listOf(c.line2, Color.Transparent))),
                    )
                }
            }
            Spacer(Modifier.width(s.s3))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(s.s1)) {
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
                if (needsYou && item.event.type == FeedTypes.QUESTION_ANSWERED) {
                    Spacer(Modifier.size(s.s1))
                    LockedStrip(stringResource(R.string.feed_locked_answers, who))
                }
                if (needsYou) {
                    Spacer(Modifier.size(s.s1))
                    FloveButton(
                        text =
                            stringResource(
                                if (item.event.type == FeedTypes.QUESTION_ANSWERED) {
                                    R.string.feed_action_answer
                                } else {
                                    R.string.feed_action_open
                                },
                            ),
                        onClick = onOpen,
                        size = FloveButtonSize.Small,
                    )
                }
            }
        }
        if (unread) {
            Dot(Modifier.align(Alignment.TopEnd).padding(top = s.s4, end = s.s4), tone = DotTone.Rose)
        }
        Icon(
            FloveIcons.ChevronRight,
            contentDescription = null,
            tint = c.text3,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = s.s2).size(CHEVRON_SIZE),
        )
    }
}

private const val ROW_TEXT_LINES = 3
private val CHEVRON_SIZE = 16.dp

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
    val c = FloveTheme.colors
    val first = row.first.event
    val mine = first.actorId == me
    val title = row.first.title?.takeIf { it.isNotBlank() }
    val name = mark(who)
    val quoted = title?.let(::mark)
    val resources = context.resources
    val raw =
        when {
            row is FeedRow.ThreadRun -> {
                val n = row.items.size
                when {
                    mine && quoted != null ->
                        resources.getQuantityString(R.plurals.feed_thread_run_mine, n, n, quoted)

                    mine -> resources.getQuantityString(R.plurals.feed_thread_run_mine_untitled, n, n)

                    quoted != null -> resources.getQuantityString(R.plurals.feed_thread_run, n, name, n, quoted)

                    else -> resources.getQuantityString(R.plurals.feed_thread_run_untitled, n, name, n)
                }
            }

            first.type == FeedTypes.QUESTION_ANSWERED -> {
                when {
                    mine && quoted != null -> context.getString(R.string.feed_question_answered_mine, quoted)
                    mine -> context.getString(R.string.feed_question_answered_mine_untitled)
                    quoted != null -> context.getString(R.string.feed_question_answered, name, quoted)
                    else -> context.getString(R.string.feed_question_answered_untitled, name)
                }
            }

            first.type == FeedTypes.THREAD_MESSAGE -> {
                when {
                    mine && quoted != null -> context.getString(R.string.feed_thread_message_mine, quoted)
                    mine -> context.getString(R.string.feed_thread_message_mine_untitled)
                    quoted != null -> context.getString(R.string.feed_thread_message, name, quoted)
                    else -> context.getString(R.string.feed_thread_message_untitled, name)
                }
            }

            first.type == FeedTypes.QUESTIONS_COMPLETED -> context.getString(R.string.feed_questions_completed)

            first.type == FeedTypes.PAIRED -> context.getString(R.string.feed_paired, name)

            first.type == FeedTypes.PREMIUM_CHANGED -> context.getString(R.string.feed_premium_changed)

            else -> context.getString(R.string.feed_generic)
        }
    return styled(raw, c.text)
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
    }

/** "now", "5 min", "2 h", "Yesterday 21:40", then the date: the words from resources, the clock from the phone. */
@Composable
internal fun relativeLabel(
    now: Instant,
    then: Instant,
): String {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    return remember(now, then, context.resources.configuration) {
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
        RelativeTime.Now -> context.getString(R.string.feed_time_now)
        is RelativeTime.Minutes -> context.getString(R.string.feed_time_minutes, time.count)
        is RelativeTime.Hours -> context.getString(R.string.feed_time_hours, time.count)
        is RelativeTime.Yesterday -> context.getString(R.string.feed_time_yesterday, clock(context, time.time, zone))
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
