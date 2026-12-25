package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeroPerson
import com.hypergrapher.flove.core.designsystem.HomeHero
import com.hypergrapher.flove.core.designsystem.JoinedFaces
import com.hypergrapher.flove.core.designsystem.moodOfKey
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the hero can do; each one is a door the page below has too. */
internal class HomeHeroActions(
    val onNudge: () -> Unit,
    val onOpenUs: () -> Unit,
    val onOpenQuestions: () -> Unit,
    val onOpenTonight: () -> Unit,
    val onAppreciate: () -> Unit,
)

/** Home's hero (docs/design/04-screens.md): the greeting, both of us, the days together, the streak, the next step. */
@Composable
internal fun HomeHeroSection(
    state: HomeUiState,
    actions: HomeHeroActions,
    scroll: () -> Int,
    animate: Boolean,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale) }
    val days = state.daysTogether?.toInt()
    val streak = state.streakCurrent
    val streakIsNumber = days == null && streak != null && streak > 0
    HomeHero(
        greeting = greeting(state),
        number = days ?: streak.takeIf { streakIsNumber },
        numberLabel =
            when {
                days != null -> pluralStringResource(R.plurals.home_days_label, days)
                streakIsNumber -> pluralStringResource(R.plurals.home_streak_label, streak ?: 0)
                else -> stringResource(R.string.home_together_names, state.myName, state.partnerName)
            },
        detail =
            state.togetherSince?.takeIf { days != null }?.let {
                stringResource(R.string.home_hero_since, it.format(dateFormat))
            },
        faces = { HeroFaces(state, actions.onNudge, animate) },
        scroll = scroll,
        // review design polish L4: without a start date the streak is the number, and still the door to Us
        onNumber = actions.onOpenUs.takeIf { streakIsNumber },
        pills = streak?.takeUnless { streakIsNumber }?.let { count -> { StreakPill(count, actions.onOpenUs) } },
        next = homeNext(state)?.let { next -> { NextStep(next, state.partnerName, actions) } },
    )
}

@Composable
private fun greeting(state: HomeUiState): String {
    val text =
        when (DayPart.of(state.hour)) {
            DayPart.Morning -> R.string.home_greeting_morning
            DayPart.Day -> R.string.home_greeting_day
            DayPart.Evening -> R.string.home_greeting_evening
            DayPart.Night -> R.string.home_greeting_night
        }
    return stringResource(text, state.myName)
}

@Composable
private fun HeroFaces(
    state: HomeUiState,
    onNudge: () -> Unit,
    animate: Boolean,
) = JoinedFaces(
    my =
        HeroPerson(
            state.myName,
            state.myAvatar.toAvatarImage(),
            mood = moodOfKey(state.feelings.mine?.mood)?.icon,
            caption = state.myName,
        ),
    partner =
        HeroPerson(
            state.partnerName,
            state.partnerAvatar.toAvatarImage(),
            here = state.partnerHere,
            listening = state.partnerListening,
            mood = moodOfKey(state.feelings.partner?.mood)?.icon,
            caption =
                if (state.partnerHere) {
                    stringResource(R.string.home_partner_here, state.partnerName)
                } else {
                    state.partnerName
                },
        ),
    heartDescription = stringResource(R.string.home_thinking_action, state.partnerName),
    onHeart = onNudge,
    animate = animate,
)

/** The shared streak: the flame and the count; a tap opens the Us tab (M10). */
@Composable
private fun StreakPill(
    count: Int,
    onClick: () -> Unit,
) = FlovePill(
    text =
        if (count > 0) {
            pluralStringResource(R.plurals.home_streak, count, count)
        } else {
            stringResource(R.string.home_streak_start)
        },
    icon = FloveIcons.Flame,
    iconTint = FloveTheme.colors.peach,
    onClick = onClick,
)

/** Why now, in a few words, and the button. */
@Composable
private fun ColumnScope.NextStep(
    next: HomeNext,
    partnerName: String,
    actions: HomeHeroActions,
) {
    val look =
        when (next) {
            HomeNext.StartQuestions -> {
                NextLook(R.string.home_next_new, R.string.home_next_answer, FloveIcons.MessageCircleQuestion)
            }

            HomeNext.YourTurn -> {
                NextLook(R.string.home_next_your_turn, R.string.home_next_answer, FloveIcons.MessageCircleQuestion)
            }

            HomeNext.ContinueQuestions -> {
                NextLook(R.string.home_next_almost, R.string.home_next_continue, FloveIcons.MessageCircleQuestion)
            }

            HomeNext.RateDay -> {
                NextLook(R.string.home_next_evening, R.string.home_tonight_rate, FloveIcons.Moon)
            }

            HomeNext.SeeAnswers -> {
                NextLook(R.string.home_next_open, R.string.today_card_see_answers, FloveIcons.Eye)
            }

            HomeNext.Appreciate -> {
                NextLook(R.string.home_next_waiting, R.string.home_appreciate, FloveIcons.HeartHandshake)
            }
        }
    Text(
        stringResource(look.reason, partnerName),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text,
        textAlign = TextAlign.Center,
    )
    FloveButton(
        text = stringResource(look.label),
        onClick =
            when (next) {
                HomeNext.RateDay -> actions.onOpenTonight
                HomeNext.Appreciate -> actions.onAppreciate
                else -> actions.onOpenQuestions
            },
        variant = FloveButtonVariant.Light,
        leadingIcon = look.icon,
    )
}

private class NextLook(
    val reason: Int,
    val label: Int,
    val icon: ImageVector,
)
