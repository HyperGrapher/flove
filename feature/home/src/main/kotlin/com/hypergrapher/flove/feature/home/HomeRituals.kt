package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeartFilled
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.LocalWindowClass
import com.hypergrapher.flove.core.designsystem.Mood
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.heartWaves
import com.hypergrapher.flove.core.designsystem.moodOfKey
import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.model.rituals.TonightStatus

/**
 * Home's rituals: the partner's mood, Tonight, then "Thinking of you" (docs/design/04-screens.md). One card per row, so
 * a sentence like "Deniz hasn't shared a feeling yet" keeps to two lines in both languages.
 */
@Composable
fun RitualCards(
    state: HomeUiState,
    onOpenTonight: () -> Unit,
    onNudge: () -> Unit,
    onAppreciate: () -> Unit,
    onShareFeeling: () -> Unit,
    onAskHow: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    /** Today's song and Song of the moment (M21A), between Tonight and "Thinking of you". */
    songs: (@Composable () -> Unit)? = null,
) {
    val spacing = FloveTheme.spacing
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        PartnerFeelingCard(state.feelings.partner, state.partnerName, onShareFeeling, onAskHow, Modifier.fillMaxWidth())
        TonightCard(state.tonight, state.partnerName, onOpenTonight, Modifier.fillMaxWidth())
        songs?.invoke()
        ThinkingOfYouCard(
            partnerName = state.partnerName,
            nudgesToday = state.nudgesToday,
            onNudge = onNudge,
            onAppreciate = onAppreciate,
            animate = animate,
        )
    }
}

/**
 * "Deniz is feeling tired" with the mood's icon and when it was shared, or "hasn't shared a feeling yet". Share mine
 * opens the feeling sheet; Ask how they are asks the partner to share (not the nudge).
 */
@Composable
private fun PartnerFeelingCard(
    feeling: Feeling?,
    partnerName: String,
    onShareMine: () -> Unit,
    onAskHow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val picked: Mood? = moodOfKey(feeling?.mood)
    FloveCard(
        modifier = modifier,
        accent = if (picked != null) c.amber else c.violet2,
        edge = picked != null,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                IconTile(
                    icon = picked?.icon ?: FloveIcons.Heart,
                    tint = if (picked != null) c.amber else c.violet2,
                    large = true,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        picked?.let { stringResource(it.sentence, partnerName) }
                            ?: stringResource(R.string.home_feeling_none, partnerName),
                        style = FloveTheme.type.section,
                        color = c.text,
                    )
                    if (feeling != null) {
                        Text(
                            stringResource(R.string.home_feeling_since, timeOf(feeling.createdAt)),
                            style = FloveTheme.type.caption,
                            color = c.text2,
                        )
                    }
                }
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                FloveButton(
                    text = stringResource(R.string.home_feeling_share),
                    onClick = onShareMine,
                    variant = FloveButtonVariant.Violet,
                    size = FloveButtonSize.Small,
                )
                FloveButton(
                    text = stringResource(R.string.home_mood_ask),
                    onClick = onAskHow,
                    variant = FloveButtonVariant.Tonal,
                    size = FloveButtonSize.Small,
                )
            }
        }
    }
}

/** A time of day in the phone's own 12 or 24 hour setting and language ("14:20", "2:20 PM"). */
@Composable
private fun timeOf(at: java.time.Instant): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return java.time.format.DateTimeFormatter
        .ofLocalizedTime(java.time.format.FormatStyle.SHORT)
        .withLocale(locale)
        .format(at.atZone(java.time.ZoneId.systemDefault()))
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
    val scene = if (LocalWindowClass.current.compact) FloveTheme.sizes.sceneSmall else FloveTheme.sizes.sceneCard
    FloveCard(
        modifier = modifier,
        variant = FloveCardVariant.Indigo,
        onClick = onOpen,
        stars = true,
        scene = { SceneArt(Scene.Moon, size = scene) },
    ) {
        Column(
            Modifier.padding(end = scene + spacing.s2).heightIn(min = scene),
            verticalArrangement = Arrangement.spacedBy(spacing.s1, Alignment.CenterVertically),
        ) {
            Text(
                stringResource(R.string.home_tonight_title).uppercase(),
                style = FloveTheme.type.eyebrow,
                color = c.indigoText,
            )
            Text(stringResource(headlineOf(status)), style = FloveTheme.type.cardTitle, color = c.text)
            Text(detailOf(status, partnerName), style = FloveTheme.type.small, color = c.text2)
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
    FloveCard(modifier = Modifier.fillMaxWidth(), variant = FloveCardVariant.Rose) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s4)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.s4),
            ) {
                BigLoveButton(
                    contentDescription = stringResource(R.string.home_thinking_action, partnerName),
                    onClick = onNudge,
                    modifier = Modifier.heartWaves(c.rose, animate),
                    pulse = animate,
                )
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.home_thinking_title), style = FloveTheme.type.section, color = c.text)
                    Text(
                        stringResource(R.string.home_thinking_body, partnerName),
                        style = FloveTheme.type.small,
                        color = c.text2,
                    )
                    if (nudgesToday > 0) {
                        FlovePill(
                            stringResource(R.string.home_thinking_count, nudgesToday),
                            Modifier.padding(top = spacing.s2),
                            tone = FlovePillTone.Rose,
                            icon = FloveIcons.HeartFilled,
                        )
                    }
                }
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
