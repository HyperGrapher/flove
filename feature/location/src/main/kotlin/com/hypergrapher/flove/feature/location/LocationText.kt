package com.hypergrapher.flove.feature.location

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.model.location.PlaceFor
import com.hypergrapher.flove.core.model.location.PlaceIcon
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.rituals.NudgeRefusal
import java.time.Duration
import java.time.Instant
import java.util.Date
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** A short message at the bottom of the screen. */
enum class LocationNote(
    @param:StringRes val text: Int,
) {
    Asked(R.string.location_note_asked),
    AskedAlready(R.string.location_note_asked_already),
    NudgeSent(R.string.location_note_nudge_sent),
    NudgeTooSoon(R.string.location_note_nudge_soon),
    NudgeEnough(R.string.location_note_nudge_enough),
    NoFix(R.string.location_note_no_fix),
    TooManyPlaces(R.string.location_note_places_full),
    NeedsAllTheTime(R.string.location_note_all_the_time),
    Offline(DesignR.string.error_network),
    Failed(DesignR.string.error_generic),
    ;

    companion object {
        /** What to say about a call that failed; null when it worked. */
        fun of(result: Outcome<*>): LocationNote? = (result as? Outcome.Failure)?.let { of(it.error) }

        private fun of(error: FloveError): LocationNote =
            when {
                error == FloveError.Network -> Offline
                error !is FloveError.LimitReached -> Failed
                error.kind == "ask_pace" -> AskedAlready
                error.kind == "places" -> TooManyPlaces
                NudgeRefusal.fromKind(error.kind) == NudgeRefusal.TooSoon -> NudgeTooSoon
                NudgeRefusal.fromKind(error.kind) == NudgeRefusal.DailyLimit -> NudgeEnough
                else -> Failed
            }
    }
}

/** "just now", "5 min ago", "2 h ago", "3 days ago". */
@Composable
internal fun agoText(
    at: Instant,
    now: Instant,
): String {
    val past = Duration.between(at, now)
    val days = past.toDays().toInt()
    return when {
        past.toMinutes() < 1 -> stringResource(R.string.location_ago_now)
        past.toHours() < 1 -> stringResource(R.string.location_ago_minutes, past.toMinutes().toInt())
        days < 1 -> stringResource(R.string.location_ago_hours, past.toHours().toInt())
        else -> pluralStringResource(R.plurals.location_ago_days, days, days)
    }
}

/** What a way to share is called, on its card and wherever a trip goes back to it. */
@StringRes
internal fun ShareMode.label(): Int =
    when (this) {
        ShareMode.Always -> R.string.location_mode_always
        ShareMode.Live -> R.string.location_mode_live
        ShareMode.OnMyWay -> R.string.location_mode_trip
    }

/** The time of day the way this phone writes it. */
@Composable
internal fun clockText(at: Instant): String = DateFormat.getTimeFormat(LocalContext.current).format(Date.from(at))

internal fun PlaceIcon.image(): ImageVector =
    when (this) {
        PlaceIcon.Home -> FloveIcons.House
        PlaceIcon.Work -> FloveIcons.Briefcase
        PlaceIcon.Study -> FloveIcons.GraduationCap
        PlaceIcon.Gym -> FloveIcons.Activity
        PlaceIcon.Food -> FloveIcons.Utensils
        PlaceIcon.Heart -> FloveIcons.Heart
        PlaceIcon.Pin -> FloveIcons.MapPin
    }

/** What the picture is called; the first ones are also good names for a place. */
@StringRes
internal fun PlaceIcon.label(): Int =
    when (this) {
        PlaceIcon.Home -> R.string.place_icon_home
        PlaceIcon.Work -> R.string.place_icon_work
        PlaceIcon.Study -> R.string.place_icon_study
        PlaceIcon.Gym -> R.string.place_icon_gym
        PlaceIcon.Food -> R.string.place_icon_food
        PlaceIcon.Heart -> R.string.place_icon_heart
        PlaceIcon.Pin -> R.string.place_icon_pin
    }

@Composable
internal fun whoText(
    who: PlaceFor,
    partner: String,
): String =
    when (who) {
        PlaceFor.Both -> stringResource(R.string.place_who_both)
        PlaceFor.Me -> stringResource(R.string.place_who_me)
        PlaceFor.Partner -> partner
    }
