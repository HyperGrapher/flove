package com.hypergrapher.flove.feature.premium

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.nav.PremiumKey
import com.hypergrapher.flove.core.premium.PremiumFeature
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val CROWN_SIZE = 84

/** What the Premium screen can do; the route wires the view model, tests wire nothing. */
class PremiumActions(
    val onBack: () -> Unit = {},
    val onSetTestPremium: (Boolean) -> Unit = {},
)

/**
 * Premium (docs/design/04-screens.md, mockup 18). Until Google Play Billing arrives (M23) the plans say "Coming soon"
 * and show no price; testers can switch test premium on or off for both partners.
 */
@Composable
fun PremiumContent(
    state: PremiumUiState,
    actions: PremiumActions,
    modifier: Modifier = Modifier,
    highlight: PremiumFeature? = null,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        FloveTopBar(
            title = stringResource(R.string.premium_title),
            scrolled = scroll.isScrolledPastTopBarThreshold(),
            onBack = actions.onBack,
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen)
                .navigationBarsPadding()
                .padding(bottom = spacing.s8),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            Hero(state)
            if (state.premium.isPremium) ActiveCard(state) else FreeForeverBox()
            if (!state.premium.isPremium) {
                PremiumList(highlight)
                Plans()
            } else {
                PremiumList(highlight)
            }
            if (state.isTester) TesterSection(state, actions)
            state.error?.let { ErrorLine(it) }
        }
    }
}

@Composable
private fun Hero(state: PremiumUiState) {
    val spacing = FloveTheme.spacing
    Column(
        Modifier.fillMaxWidth().padding(top = spacing.s2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        // Placeholder for the crown art (art/images-to-generate.md): a warm disc with the icon.
        Box(
            Modifier.size(CROWN_SIZE.dp).clip(CircleShape).background(FloveBrushes.warm),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                FloveIcons.Crown,
                contentDescription = null,
                tint = FloveTheme.colors.onAccent,
                modifier = Modifier.size(FloveTheme.spacing.s10),
            )
        }
        Text(
            stringResource(R.string.premium_headline),
            style = FloveTheme.type.title,
            color = FloveTheme.colors.text,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.premium_subline),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
        if (state.partnerName.isNotBlank()) {
            FlovePill(
                text = stringResource(R.string.premium_partner_too, state.partnerName),
                tone = FlovePillTone.Violet,
            )
        }
    }
}

@Composable
private fun FreeForeverBox() {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.mint.copy(alpha = 0.12f))
            .border(1.dp, c.mint.copy(alpha = 0.35f), shape)
            .padding(FloveTheme.spacing.s4),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            FloveIcons.CircleCheck,
            contentDescription = null,
            tint = c.mint,
            modifier = Modifier.size(FloveTheme.spacing.s6),
        )
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
            Text(stringResource(R.string.premium_free_title), style = FloveTheme.type.label, color = c.mint)
            Text(stringResource(R.string.premium_free_body), style = FloveTheme.type.small, color = c.text2)
        }
    }
}

@Composable
private fun ActiveCard(state: PremiumUiState) {
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) }
    FloveCard(Modifier.fillMaxWidth(), variant = FloveCardVariant.Violet) {
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
            FlovePill(
                text =
                    when (state.premium.source) {
                        PremiumSource.Test -> stringResource(R.string.premium_source_test)
                        PremiumSource.Play -> stringResource(R.string.premium_source_play)
                        PremiumSource.None -> stringResource(com.hypergrapher.flove.core.premium.R.string.premium_pill)
                    },
                tone = FlovePillTone.Premium,
                icon = FloveIcons.Crown,
            )
            Text(
                stringResource(R.string.premium_active_title),
                style = FloveTheme.type.heading,
                color = FloveTheme.colors.text,
            )
            val until = state.premium.until
            if (state.premium.source == PremiumSource.Play && until != null) {
                Text(
                    stringResource(
                        R.string.premium_renews,
                        until.atZone(ZoneId.systemDefault()).toLocalDate().format(dateFormat),
                    ),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                )
            } else if (state.premium.source == PremiumSource.Test) {
                Text(
                    stringResource(R.string.premium_test_note),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                )
            }
        }
    }
}

@Composable
private fun PremiumList(highlight: PremiumFeature?) {
    val c = FloveTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        Text(stringResource(R.string.premium_list_title), style = FloveTheme.type.section, color = c.text)
        PremiumFeature.entries.filter { it.inList }.forEach { feature ->
            val shape = RoundedCornerShape(FloveTheme.radii.xl)
            val marked =
                feature == highlight ||
                    (feature == PremiumFeature.QuestionPacks && highlight == PremiumFeature.QuestionHistory)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(c.card)
                    .border(1.dp, if (marked) c.violetLine else c.line, shape)
                    .padding(FloveTheme.spacing.s3),
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(feature.icon, tint = if (marked) c.violet2 else c.peach)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(feature.title), style = FloveTheme.type.label, color = c.text)
                    Text(stringResource(feature.body), style = FloveTheme.type.small, color = c.text2)
                }
            }
        }
        Text(
            stringResource(R.string.premium_free_footer),
            style = FloveTheme.type.small,
            color = c.text3,
            modifier = Modifier.padding(top = FloveTheme.spacing.s1),
        )
    }
}

@Composable
private fun Plans() {
    val c = FloveTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        Text(stringResource(R.string.premium_plans_title), style = FloveTheme.type.section, color = c.text)
        listOf(R.string.premium_plan_yearly, R.string.premium_plan_monthly).forEach { plan ->
            FloveCard(Modifier.fillMaxWidth(), variant = FloveCardVariant.Flat) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
                ) {
                    Text(
                        stringResource(plan),
                        style = FloveTheme.type.label,
                        color = c.text,
                        modifier = Modifier.weight(1f),
                    )
                    FlovePill(text = stringResource(R.string.premium_coming_soon), tone = FlovePillTone.Neutral)
                }
            }
        }
        Text(stringResource(R.string.premium_plans_note), style = FloveTheme.type.small, color = c.text3)
    }
}

@Composable
private fun TesterSection(
    state: PremiumUiState,
    actions: PremiumActions,
) {
    val on = state.premium.source == PremiumSource.Test
    val real = state.premium.source == PremiumSource.Play
    if (real) return
    FloveButton(
        text = stringResource(if (on) R.string.premium_tester_off else R.string.premium_tester_on),
        onClick = { actions.onSetTestPremium(!on) },
        modifier = Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Ghost,
        loading = state.busy,
    )
}

@Composable
private fun ErrorLine(error: FloveError) {
    Text(
        stringResource(
            when (error) {
                FloveError.Network -> R.string.premium_error_network
                FloveError.Forbidden -> R.string.premium_error_forbidden
                else -> R.string.premium_error_unknown
            },
        ),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun PremiumRoute(
    highlight: String?,
    onBack: () -> Unit,
    viewModel: PremiumViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PremiumContent(
        state = state,
        actions = PremiumActions(onBack = onBack, onSetTestPremium = viewModel::setTestPremium),
        highlight = PremiumFeature.fromId(highlight),
    )
}

/** Registers the Premium destination; it is pushed on top of Home (or whichever tab asked for it). */
fun EntryProviderScope<NavKey>.premiumEntry(onBack: () -> Unit) {
    entry<PremiumKey> { key -> PremiumRoute(highlight = key.highlight, onBack = onBack) }
}
