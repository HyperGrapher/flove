package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.AvatarPair
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTabBarDefaults
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeartBurst
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.nav.HomeKey
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The paired Home placeholder: both of you, and how long you have been together. The real Home comes in M05. */
@Composable
fun HomeContent(
    state: HomeUiState,
    modifier: Modifier = Modifier,
    burstTrigger: Int = 0,
    onOpenQuestions: () -> Unit = {},
    onOpenPremium: () -> Unit = {},
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screen)
                .padding(top = spacing.s8, bottom = FloveTabBarDefaults.contentBottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            AvatarPair(
                myInitial = state.myName,
                partnerInitial = state.partnerName,
                size = AvatarSize.Xl,
                myImage = state.myAvatar.toAvatarImage(),
                partnerImage = state.partnerAvatar.toAvatarImage(),
            )
            Text(
                stringResource(R.string.home_together_names, state.myName, state.partnerName),
                style = FloveTheme.type.title,
                color = colors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.s3),
            )
            state.togetherSince?.let { since ->
                Text(
                    stringResource(R.string.home_together_since, since.format(dateFormat)),
                    style = FloveTheme.type.body,
                    color = colors.text2,
                    textAlign = TextAlign.Center,
                )
            }
            state.daysTogether?.let { days ->
                Text(
                    pluralStringResource(R.plurals.home_days_together, days.toInt(), days.toInt()),
                    style = FloveTheme.type.label,
                    color = colors.roseText,
                    textAlign = TextAlign.Center,
                )
            }
            TodayCard(state.today, state.partnerName, onOpenQuestions)
            Text(
                stringResource(R.string.home_coming_soon_hint),
                style = FloveTheme.type.small,
                color = colors.text3,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = spacing.s6),
            )
        }
        HomeMenu(onOpenPremium, Modifier.align(Alignment.TopEnd).statusBarsPadding())
        HeartBurst(trigger = burstTrigger, modifier = Modifier.padding(top = spacing.s8))
    }
}

/** The temporary overflow menu (Settings arrives in M16): Premium for everybody. */
@Composable
private fun HomeMenu(
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val colors = FloveTheme.colors
    Box(modifier) {
        FloveIconButton(FloveIcons.MoreVertical, stringResource(R.string.home_menu_cd), { open = true })
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = colors.surface,
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.home_menu_premium),
                        style = FloveTheme.type.label,
                        color = colors.text,
                    )
                },
                leadingIcon = { Icon(FloveIcons.Crown, contentDescription = null, tint = colors.peach) },
                onClick = {
                    open = false
                    onOpenPremium()
                },
            )
        }
    }
}

@Composable
fun HomeRoute(
    onOpenQuestions: () -> Unit,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val burst by viewModel.burst.collectAsStateWithLifecycle()
    HomeContent(state, modifier, burstTrigger = burst, onOpenQuestions = onOpenQuestions, onOpenPremium = onOpenPremium)
}

/** Registers this tab's root destination with the app's Navigation 3 host. */
fun EntryProviderScope<NavKey>.homeEntry(
    onOpenQuestions: () -> Unit,
    onOpenPremium: () -> Unit,
) {
    entry<HomeKey> { HomeRoute(onOpenQuestions = onOpenQuestions, onOpenPremium = onOpenPremium) }
}
