package com.hypergrapher.flove.core.ui.games

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.ExperimentCard
import com.hypergrapher.flove.core.designsystem.games.MyFace
import com.hypergrapher.flove.core.designsystem.games.PartnerFace
import com.hypergrapher.flove.core.designsystem.games.SharedWish
import com.hypergrapher.flove.core.designsystem.games.WeekDot
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.games.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.Experiment
import com.hypergrapher.flove.core.model.games.ExperimentWish
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.ui.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** "December 29" in the app's language; [skeleton] as `DateFormat.getBestDateTimePattern` takes it. */
@Composable
fun dayText(
    day: LocalDate,
    skeleton: String = "MMMMd",
): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(day, skeleton, locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(day)
    }
}

/** "Wednesday" in the app's language, on this phone's clock. */
@Composable
fun weekdayText(at: Instant): String =
    at
        .atZone(ZoneId.systemDefault())
        .dayOfWeek
        .getDisplayName(TextStyle.FULL_STANDALONE, LocalConfiguration.current.locales[0])

/** A wish goes on from "I'd love it if we…", so away from the field it keeps the dots. */
fun wishText(wish: String): String = if (wish.firstOrNull()?.isLowerCase() == true) "…$wish" else wish

/** What can be done with an experiment; [busy] while one of them is on its way. */
class ExperimentActions(
    val onStatus: (String) -> Unit = {},
    /** Offers the two wishes of the check-up again. */
    val onChange: () -> Unit = {},
    val busy: Boolean = false,
)

/**
 * This week's experiment: whose wish it was, the seven days, and "Did we try it this week?" (docs/design/
 * 13-explore-games.md §10). Either of us answers for both; "Not yet" can still become a yes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExperimentPanel(
    stored: Experiment,
    people: GamePeople,
    actions: ExperimentActions,
    modifier: Modifier = Modifier,
    ask: Boolean = true,
) {
    // the server's day is as old as the last fetch; the phone's is not (L1)
    val experiment = people.today?.let { stored.copy(today = it) } ?: stored
    val locale = LocalConfiguration.current.locales[0]
    val end = dayText(experiment.endsOn)
    val whose =
        if (experiment.from == people.myId) {
            stringResource(R.string.game_exp_yours)
        } else {
            stringResource(R.string.game_exp_theirs, people.partner)
        }
    val until = stringResource(if (experiment.over) R.string.game_exp_ended else R.string.game_exp_until, end)
    val dayCount = experiment.days.size
    ExperimentCard(
        experiment.areaTitle.orEmpty(),
        optionIcon(experiment.icon),
        wishText(experiment.title),
        stringResource(R.string.game_exp_note, whose, until),
        experiment.days.mapIndexed { i, day ->
            WeekDot(
                day.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                today = i == experiment.dayIndex,
                past = i < experiment.dayIndex,
            )
        },
        if (experiment.over) {
            until
        } else {
            stringResource(R.string.game_exp_day, (experiment.dayIndex + 1).coerceIn(1, dayCount), dayCount)
        },
        GameType.GrowTogether.color,
        modifier,
    ) {
        if (experiment.triedBefore && !experiment.tried) {
            Text(
                stringResource(R.string.game_exp_again),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.mint,
            )
        }
        if (ask) {
            Text(
                stringResource(
                    when {
                        experiment.tried -> R.string.game_exp_tried
                        experiment.notYet && !experiment.over -> R.string.game_exp_not_yet
                        experiment.over -> R.string.game_exp_ask_past
                        else -> R.string.game_exp_ask
                    },
                ),
                style = FloveTheme.type.label,
                color = if (experiment.tried) FloveTheme.colors.mint else FloveTheme.colors.text,
            )
        }
        ExperimentButtons(experiment, actions, ask)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExperimentButtons(
    experiment: Experiment,
    actions: ExperimentActions,
    ask: Boolean,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        // once the week is over it was tried or it was not: "Not yet" no longer fits (L15)
        if (ask && !experiment.tried) {
            FloveButton(
                stringResource(R.string.game_exp_yes),
                { actions.onStatus(Experiment.STATUS_TRIED) },
                variant = FloveButtonVariant.Soft,
                modifier = Modifier.minimumInteractiveComponentSize(),
                size = FloveButtonSize.Small,
                enabled = !actions.busy,
            )
            if (!experiment.notYet) {
                FloveButton(
                    stringResource(if (experiment.over) R.string.game_exp_no_past else R.string.game_exp_no),
                    { actions.onStatus(Experiment.STATUS_NOT_TRIED) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    variant = FloveButtonVariant.Tonal,
                    size = FloveButtonSize.Small,
                    enabled = !actions.busy,
                )
            }
        }
        FloveButton(
            stringResource(R.string.game_exp_change),
            actions.onChange,
            modifier = Modifier.minimumInteractiveComponentSize(),
            variant = if (ask) FloveButtonVariant.Ghost else FloveButtonVariant.Tonal,
            size = FloveButtonSize.Small,
            enabled = !actions.busy,
        )
    }
}

/** Which of our two wishes to try for a week. Content of a bottom sheet. */
@Composable
fun ColumnScope.WishSheet(
    wishes: List<ExperimentWish>,
    people: GamePeople,
    busy: Boolean,
    onPick: (ExperimentWish) -> Unit,
) {
    val days = Experiment.DAYS
    Text(stringResource(R.string.game_exp_pick), style = FloveTheme.type.heading, color = FloveTheme.colors.text)
    Text(
        pluralStringResource(R.plurals.game_exp_pick_text, days, days),
        Modifier.padding(top = FloveTheme.spacing.s1),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
    )
    Column(
        Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(top = FloveTheme.spacing.s4),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        wishes.forEachIndexed { i, wish ->
            val whose =
                if (wish.user == people.myId) {
                    stringResource(R.string.game_exp_yours)
                } else {
                    stringResource(R.string.game_exp_theirs, people.partner)
                }
            SharedWish(
                wishText(wish.wish),
                optionIcon(wish.icon),
                people.faces,
                GameType.GrowTogether.color,
                index = i,
                note = wish.areaTitle?.let { stringResource(R.string.game_exp_note, it, whose) } ?: whose,
                face = {
                    if (wish.user == people.myId) {
                        MyFace(people.faces, AvatarSize.Sm)
                    } else {
                        PartnerFace(people.faces, AvatarSize.Sm)
                    }
                },
            ) {
                FloveButton(
                    stringResource(R.string.game_exp_start),
                    { onPick(wish) },
                    Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                    size = FloveButtonSize.Small,
                    leadingIcon = FloveIcons.FlaskConical,
                    enabled = !busy,
                )
            }
        }
    }
}
