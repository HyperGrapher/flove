package com.hypergrapher.flove.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.ui.graphics.ImageBitmap
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.moodOfKey
import com.hypergrapher.flove.core.designsystem.widgets.FaceCard
import com.hypergrapher.flove.core.designsystem.widgets.FacePerson
import com.hypergrapher.flove.core.designsystem.widgets.HeartState
import com.hypergrapher.flove.core.designsystem.widgets.WidgetFace
import com.hypergrapher.flove.core.model.calendar.EventTimes
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetNext
import com.hypergrapher.flove.core.model.widget.WidgetPerson
import com.hypergrapher.flove.core.model.widget.WidgetQuestions
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** What tapping the heart led to, shown on the widget for a few seconds. */
enum class NudgeNote { Sending, Sent, TooSoon, DailyLimit, Failed }

/** The two photos, when the phone has them. */
data class FacePhotos(
    val me: ImageBitmap? = null,
    val partner: ImageBitmap? = null,
)

/** How this phone writes times and dates right now. */
data class WidgetFormat(
    val language: String,
    val zone: ZoneId,
    val twentyFourHour: Boolean,
) {
    companion object {
        fun of(context: Context) =
            WidgetFormat(
                context.resources.configuration.locales[0]
                    .toLanguageTag(),
                ZoneId.systemDefault(),
                DateFormat.is24HourFormat(context),
            )
    }
}

private const val DAY_SKELETON = "EEEdMMM"

/**
 * The countdown's date. Some phones have no pattern for the skeleton and hand it back unchanged, which reads as
 * "Sa.19Dez."; then the locale's own medium date is used (review M18 L2).
 */
internal fun dayFormatter(
    pattern: String,
    locale: Locale,
): DateTimeFormatter =
    if (pattern == DAY_SKELETON) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    } else {
        DateTimeFormatter.ofPattern(pattern, locale)
    }

/** Puts a [WidgetBoard] into words. [context] must already be in the app's language. */
class WidgetFaces(
    private val context: Context,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val twentyFourHour: Boolean = DateFormat.is24HourFormat(context),
) {
    private val locale = context.resources.configuration.locales[0]
    private val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    private val weekday = dayFormatter(DateFormat.getBestDateTimePattern(locale, DAY_SKELETON), locale)

    fun face(
        kind: WidgetKind,
        board: WidgetBoard,
        photos: FacePhotos = FacePhotos(),
        note: NudgeNote? = null,
    ): WidgetFace =
        when (board) {
            WidgetBoard.SignedOut -> {
                invite(R.string.widget_signed_out_title, R.string.widget_signed_out_line, Scene.Hearts)
            }

            WidgetBoard.NotPaired -> {
                invite(R.string.widget_not_paired_title, R.string.widget_not_paired_line, Scene.Hearts)
            }

            is WidgetBoard.Together -> {
                when (kind) {
                    WidgetKind.Days -> days(board, photos)
                    WidgetKind.Countdown -> countdown(board.next)
                    WidgetKind.Feeling -> feeling(board, photos, note)
                    WidgetKind.Questions -> questions(board)
                }
            }
        }

    private fun days(
        board: WidgetBoard.Together,
        photos: FacePhotos,
    ): WidgetFace {
        val days = board.days
        val since = board.since
        if (days == null || since == null) {
            return invite(R.string.widget_days_none_title, R.string.widget_days_none_line, Scene.Calendar)
        }
        val number = NumberFormat.getIntegerInstance(locale).format(days)
        val count = days.toInt()
        return WidgetFace.Days(
            spoken = text(R.string.widget_days_spoken, plural(R.plurals.widget_days_count, count, number), day(since)),
            cap = cap(text(R.string.widget_days_cap)),
            number = number,
            unit = plural(R.plurals.widget_days_unit, count),
            since = text(R.string.widget_days_since, day(since)),
            me = person(board.me, AvatarTone.Me, photos.me),
            partner = person(board.partner, AvatarTone.Partner, photos.partner),
        )
    }

    private fun day(day: LocalDate) = day.format(date)

    private fun countdown(next: WidgetNext?): WidgetFace {
        if (next == null) {
            return invite(R.string.widget_next_none_title, R.string.widget_next_none_line, Scene.Calendar)
        }
        val clock = next.startsAt?.let { EventTimes.clock(it, next.zone, twentyFourHour, locale) }
        val onDay = next.day.format(weekday)
        val timed = clock?.let { text(R.string.widget_next_time_title, it, next.title) } ?: next.title
        val cap = cap(text(R.string.widget_next_cap))
        return when (val left = next.countdown) {
            WidgetNext.Countdown.Today -> {
                val today = text(R.string.widget_next_today)
                WidgetFace.Countdown(spokenNext(today, timed), cap, today, timed, today = true)
            }

            WidgetNext.Countdown.Tomorrow -> {
                val tomorrow = text(R.string.widget_next_tomorrow)
                WidgetFace.Countdown(spokenNext(tomorrow, timed), cap, tomorrow, timed, onDay)
            }

            is WidgetNext.Countdown.Days -> {
                val count = left.days.toInt()
                val number = NumberFormat.getIntegerInstance(locale).format(left.days)
                WidgetFace.Countdown(
                    spoken = spokenNext(plural(R.plurals.widget_next_in, count, number), next.title),
                    cap = cap,
                    big = number,
                    line = plural(R.plurals.widget_next_unit, count, next.title),
                    detail = clock?.let { text(R.string.widget_next_day_time, onDay, it) } ?: onDay,
                )
            }
        }
    }

    private fun spokenNext(
        whenever: String,
        what: String,
    ) = text(R.string.widget_next_spoken, whenever, what)

    private fun feeling(
        board: WidgetBoard.Together,
        photos: FacePhotos,
        note: NudgeNote?,
    ): WidgetFace {
        val name = name(board.partner)
        val partner = person(board.partner, AvatarTone.Partner, photos.partner)
        if (note != null) return noted(note, name, partner)
        val feeling = board.feeling
        val mood = moodOfKey(feeling?.mood)
        val heart = board.nudgedAt?.takeIf { feeling == null || it.isAfter(feeling.createdAt) }
        val sentence = mood?.let { context.getString(it.sentence, name) }
        return when {
            heart != null -> {
                val title = text(R.string.widget_heart_title, name)
                val at = text(R.string.widget_heart_at, clock(heart))
                WidgetFace.Feeling(
                    spoken = listOfNotNull(title, at, sentence).joinToString(". "),
                    cap = cap(text(R.string.widget_heart_cap)),
                    title = title,
                    short = title,
                    detail = sentence ?: at,
                    partner = partner,
                    icon = FloveIcons.HeartFilled,
                    received = true,
                )
            }

            feeling != null && mood != null && sentence != null -> {
                val since = text(R.string.widget_feeling_since, clock(feeling.createdAt))
                WidgetFace.Feeling(
                    spoken = "$sentence, $since",
                    cap = cap(text(R.string.widget_feeling_cap, name)),
                    title = context.getString(mood.label),
                    short = sentence,
                    detail = since,
                    partner = partner,
                    icon = mood.icon,
                )
            }

            else -> {
                val title = text(R.string.widget_feeling_none_title, name)
                val line = text(R.string.widget_feeling_none_line)
                WidgetFace.Feeling("$title $line", cap(name), title, title, line, partner, icon = null)
            }
        }
    }

    private fun noted(
        note: NudgeNote,
        name: String,
        partner: FacePerson,
    ): WidgetFace {
        val title =
            when (note) {
                NudgeNote.Sending -> text(R.string.widget_nudge_sending)
                NudgeNote.Sent -> text(R.string.widget_nudge_sent, name)
                NudgeNote.TooSoon -> text(R.string.widget_nudge_too_soon)
                NudgeNote.DailyLimit -> text(R.string.widget_nudge_limit)
                NudgeNote.Failed -> text(R.string.widget_nudge_failed)
            }
        val state =
            when (note) {
                NudgeNote.Sending -> HeartState.Sending
                NudgeNote.Sent -> HeartState.Sent
                NudgeNote.Failed -> HeartState.Failed
                NudgeNote.TooSoon, NudgeNote.DailyLimit -> HeartState.Ready
            }
        val line = if (note == NudgeNote.Failed) text(R.string.widget_nudge_failed_line) else null
        val spoken = listOfNotNull(title, line).joinToString(". ")
        val cap = cap(text(R.string.widget_nudge_cap, name))
        return WidgetFace.Feeling(spoken, cap, title, title, line, partner, FloveIcons.HeartFilled, state)
    }

    private fun questions(board: WidgetBoard.Together): WidgetFace {
        val name = name(board.partner)
        val today = board.questions
        val title: String
        val line: String
        when (today) {
            is WidgetQuestions.New -> {
                title = text(R.string.widget_questions_new)
                line = text(R.string.widget_questions_new_line)
            }

            is WidgetQuestions.Open -> {
                title = plural(R.plurals.widget_questions_left, today.left, today.left)
                line = text(R.string.widget_questions_new_line)
            }

            is WidgetQuestions.PartnerWaits -> {
                title = text(R.string.widget_questions_waiting, name)
                line = plural(R.plurals.widget_questions_left, today.left, today.left)
            }

            is WidgetQuestions.WaitingForPartner -> {
                title = text(R.string.widget_questions_done)
                line = plural(R.plurals.widget_questions_theirs, today.left, today.left, name)
            }

            is WidgetQuestions.AllOpen -> {
                title = text(R.string.widget_questions_open)
                line = text(R.string.widget_questions_open_line)
            }
        }
        val cap = text(R.string.widget_questions_cap)
        return WidgetFace.Questions(
            spoken = "$cap. $title. $line",
            cap = cap(cap),
            title = title,
            detail = line,
            cards = today.cards.map { FaceCard(it.mine, it.theirs) },
            waiting = today is WidgetQuestions.PartnerWaits,
        )
    }

    /** What a screen reader says on the heart. */
    fun heartAction(board: WidgetBoard): String =
        text(R.string.widget_nudge_action, (board as? WidgetBoard.Together)?.let { name(it.partner) }.orEmpty())

    private fun invite(
        title: Int,
        line: Int,
        scene: Scene,
    ) = WidgetFace.Invite("${text(title)}. ${text(line)}", text(title), text(line), scene)

    private fun person(
        person: WidgetPerson,
        tone: AvatarTone,
        photo: ImageBitmap?,
    ) = FacePerson(
        person.name
            .trim()
            .take(1)
            .uppercase(locale),
        tone,
        photo,
    )

    private fun name(person: WidgetPerson) = person.name.ifBlank { text(R.string.widget_partner_fallback) }

    // the same rule as the calendar, so a time reads alike on both (review M18 L1)
    private fun clock(at: Instant) = EventTimes.clock(at, zone, twentyFourHour, locale)

    private fun cap(text: String) = text.uppercase(locale)

    private fun text(
        id: Int,
        vararg args: Any,
    ): String = context.getString(id, *args)

    private fun plural(
        id: Int,
        count: Int,
        vararg args: Any,
    ): String = context.resources.getQuantityString(id, count, *args)
}
