package com.hypergrapher.flove.feature.letters

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterTrigger
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The label of an "Open when…" preset (the write sheet's buttons). */
@StringRes
internal fun LetterOccasion.labelRes(): Int =
    when (this) {
        LetterOccasion.Date -> R.string.letters_occasion_date
        LetterOccasion.FeelSad -> R.string.letters_occasion_feel_sad
        LetterOccasion.MissMe -> R.string.letters_occasion_miss_me
        LetterOccasion.CantSleep -> R.string.letters_occasion_cant_sleep
        LetterOccasion.Anniversary -> R.string.letters_occasion_anniversary
        LetterOccasion.Anytime -> R.string.letters_occasion_anytime
    }

/**
 * The sentence a mood letter waits on. [senderIsMe] picks the sender's view ("Opens when Deniz feels sad") or the
 * receiver's ("Opens when you feel sad"); the partner's name fills the other person's place. Null for the other
 * presets.
 */
@StringRes
internal fun LetterOccasion.conditionRes(senderIsMe: Boolean): Int? =
    when (this) {
        LetterOccasion.FeelSad -> {
            if (senderIsMe) R.string.letters_when_feel_sad_them else R.string.letters_when_feel_sad_you
        }

        LetterOccasion.MissMe -> {
            if (senderIsMe) R.string.letters_when_miss_me_them else R.string.letters_when_miss_me_you
        }

        LetterOccasion.CantSleep -> {
            if (senderIsMe) R.string.letters_when_cant_sleep_them else R.string.letters_when_cant_sleep_you
        }

        LetterOccasion.Date, LetterOccasion.Anniversary, LetterOccasion.Anytime -> {
            null
        }
    }

/** A day as the phone's language writes it ("Dec 14, 2026"). */
internal fun formatDay(day: LocalDate): String = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** The day of an instant in the phone's own zone. */
internal fun formatInstantDay(
    instant: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): String = formatDay(instant.atZone(zone).toLocalDate())

/** A time of day as the phone's clock writes it ("18:30" or "6:30 PM"). */
internal fun formatTime(time: LocalTime): String = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** "From Deniz · Dec 14" for letters I received, "To Deniz · Dec 14" for mine, "Opens Oct 30" for a date letter. */
@Composable
internal fun letterCaption(
    letter: Letter,
    senderIsMe: Boolean,
    partnerName: String,
): String {
    if (letter.isDraft) return stringResource(R.string.letters_draft_caption)
    if (letter.isWaiting && letter.trigger == LetterTrigger.Date) {
        return stringResource(
            R.string.letters_opens_on,
            partnerName,
            formatInstantDay(letter.openAt ?: letter.createdAt),
        )
    }
    val day = formatInstantDay(letter.sealedAt ?: letter.createdAt)
    return if (senderIsMe) {
        stringResource(R.string.letters_to, partnerName, day)
    } else {
        stringResource(R.string.letters_from, partnerName, day)
    }
}
