package com.hypergrapher.flove.feature.home

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.BigLoveButton
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.Mood
import com.hypergrapher.flove.core.model.rituals.MoodEntry
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.model.rituals.TonightStatus
import com.hypergrapher.flove.feature.rituals.moodOfKey

/**
 * Home's rituals: the partner's mood and Tonight side by side, then "Thinking of you" (docs/design/04-screens.md).
 * Two half-width cards on wide screens, stacked on compact ones.
 */
@Composable
fun RitualCards(
    state: HomeUiState,
    onOpenTonight: () -> Unit,
    onNudge: () -> Unit,
    onAppreciate: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val spacing = FloveTheme.spacing
    val compact = LocalWindowClass.current.compact
    val tonight = state.tonight
    val mood = tonight?.partnerMood
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        if (compact) {
            PartnerMoodCard(mood, state.partnerName, onNudge, Modifier.fillMaxWidth())
            TonightCard(tonight, state.partnerName, onOpenTonight, Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
                PartnerMoodCard(mood, state.partnerName, onNudge, Modifier.weight(1f))
                TonightCard(tonight, state.partnerName, onOpenTonight, Modifier.weight(1f))
            }
        }
        ThinkingOfYouCard(
            partnerName = state.partnerName,
            nudgesToday = state.nudgesToday,
            onNudge = onNudge,
            onAppreciate = onAppreciate,
            animate = animate,
        )
    }
}

@Composable
private fun PartnerMoodCard(
    mood: MoodEntry?,
    partnerName: String,
    onAskHow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val picked: Mood? = moodOfKey(mood?.mood)
    FloveCard(modifier = modifier, variant = FloveCardVariant.Default) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(
                    icon = picked?.icon ?: FloveIcons.Heart,
                    tint =
                        if (picked !=
                            null
                        ) {
                            c.amber
                        } else {
                            c.violet2
                        },
                    compact = true,
                )
                Spacer(Modifier.weight(1f))
                mood?.let {
                    Text(
                        DateUtils
                            .getRelativeTimeSpanString(
                                it.createdAt.toEpochMilli(),
                                System.currentTimeMillis(),
                                DateUtils.MINUTE_IN_MILLIS,
                            ).toString(),
                        style = FloveTheme.type.caption,
                        color = c.text3,
                    )
                }
            }
            Text(
                stringResource(R.string.home_mood_title, partnerName),
                style = FloveTheme.type.caption,
                color = c.text3,
            )
            Text(
                picked?.let { stringResource(it.label) } ?: stringResource(R.string.home_mood_none),
                style = FloveTheme.type.heading,
                color = c.text,
            )
            FloveButton(
                text = stringResource(R.string.home_mood_ask),
                onClick = onAskHow,
                variant = FloveButtonVariant.Tonal,
                size = FloveButtonSize.Small,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TonightCard(
    tonight: TonightState?,
    partnerName: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val status = tonight?.status ?: TonightStatus.NotRated
    FloveCard(modifier = modifier, variant = FloveCardVariant.Indigo, onClick = onOpen) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
            IconTile(icon = FloveIcons.Moon, tint = c.indigo, compact = true)
            Text(stringResource(R.string.home_tonight_title), style = FloveTheme.type.caption, color = c.text3)
            Text(stringResource(headlineOf(status)), style = FloveTheme.type.heading, color = c.text)
            Text(detailOf(status, partnerName), style = FloveTheme.type.caption, color = c.text2)
        }
    }
}

private fun headlineOf(status: TonightStatus): Int =
    when (status) {
        TonightStatus.NotRated, TonightStatus.PartnerRatedFirst -> R.string.home_tonight_rate
        TonightStatus.WaitingForPartner -> R.string.home_tonight_waiting_title
        TonightStatus.BothDone -> R.string.home_tonight_both_title
    }

@Composable
private fun detailOf(
    status: TonightStatus,
    partnerName: String,
): String =
    when (status) {
        TonightStatus.NotRated -> stringResource(R.string.home_tonight_not_rated)
        TonightStatus.PartnerRatedFirst -> stringResource(R.string.home_tonight_partner_first, partnerName)
        TonightStatus.WaitingForPartner -> stringResource(R.string.home_tonight_waiting_detail, partnerName)
        TonightStatus.BothDone -> stringResource(R.string.home_tonight_both_detail)
    }

@Composable
private fun ThinkingOfYouCard(
    partnerName: String,
    nudgesToday: Int,
    onNudge: () -> Unit,
    onAppreciate: () -> Unit,
    animate: Boolean,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    FloveCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                BigLoveButton(
                    contentDescription = stringResource(R.string.home_thinking_action, partnerName),
                    onClick = onNudge,
                    pulse = animate,
                )
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.home_thinking_title), style = FloveTheme.type.label, color = c.text)
                    Text(
                        stringResource(R.string.home_thinking_body, partnerName),
                        style = FloveTheme.type.caption,
                        color = c.text2,
                    )
                }
                Text(
                    stringResource(R.string.home_thinking_count, nudgesToday),
                    style = FloveTheme.type.caption,
                    color = c.text3,
                )
            }
            FloveButton(
                text = stringResource(R.string.home_appreciate),
                onClick = onAppreciate,
                variant = FloveButtonVariant.Soft,
                size = FloveButtonSize.Small,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
