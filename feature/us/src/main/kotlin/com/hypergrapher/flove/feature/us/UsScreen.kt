package com.hypergrapher.flove.feature.us

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.CoupleHeader
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTabBarDefaults
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.SpaceTile
import com.hypergrapher.flove.core.designsystem.StatTile
import com.hypergrapher.flove.core.designsystem.StreakWeek
import com.hypergrapher.flove.core.designsystem.WarmIconTile
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.nav.UsKey
import com.hypergrapher.flove.core.model.streak.CoupleStats
import com.hypergrapher.flove.core.model.streak.StreakState
import com.hypergrapher.flove.feature.rituals.AppreciationSheet
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The Us tab: the couple's home base (docs/design/04-screens.md §5, 14-us.html). */
@Composable
fun UsRoute(
    onOpenLetters: () -> Unit,
    onOpenJar: () -> Unit,
    onOpenPremium: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalendar: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: UsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    val toast = rememberFloveToastState()
    val scope = rememberCoroutineScope()
    var appreciating by rememberSaveable { mutableStateOf(false) }
    val sentText = stringResource(R.string.us_appreciate_sent, state.partnerName)
    Box(modifier.fillMaxSize()) {
        UsContent(
            state = state,
            onOpenLetters = onOpenLetters,
            onOpenJar = onOpenJar,
            onOpenPremium = onOpenPremium,
            onOpenSettings = onOpenSettings,
            onOpenCalendar = onOpenCalendar,
            onAppreciate = { appreciating = true },
        )
        if (appreciating) {
            AppreciationSheet(
                onDismiss = { appreciating = false },
                onSent = {
                    appreciating = false
                    scope.launch { toast.show(sentText) }
                },
                onOpenPremium = onOpenPremium,
            )
        }
        FloveToastHost(toast)
    }
}

/** The Us tab without its view model: the couple header, the streak card, the doors, the jar and the counts. */
@Composable
fun UsContent(
    state: UsUiState,
    modifier: Modifier = Modifier,
    onOpenLetters: () -> Unit = {},
    onOpenJar: () -> Unit = {},
    onOpenPremium: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onAppreciate: () -> Unit = {},
) {
    val spacing = FloveTheme.spacing
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) }
    val scroll = rememberScrollState()
    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scroll)
                .padding(bottom = FloveTabBarDefaults.contentBottomPadding),
        ) {
            CoupleHeader(
                myName = state.myName,
                partnerName = state.partnerName,
                subtitle = headerSubtitle(state, dateFormat),
                myImage = state.myAvatar.toAvatarImage(),
                partnerImage = state.partnerAvatar.toAvatarImage(),
                modifier = Modifier.padding(top = spacing.s8),
            )
            Column(
                Modifier.padding(horizontal = spacing.screen),
                verticalArrangement = Arrangement.spacedBy(spacing.s3),
            ) {
                state.streak?.let { streak -> StreakCard(streak, state.partnerName) }
                SpaceSection(state, onOpenLetters, onOpenJar, onOpenPremium, onOpenSettings, onOpenCalendar)
                SectionHeader(
                    title = stringResource(R.string.us_jar_title),
                    actionText = stringResource(R.string.us_jar_open),
                    onAction = onOpenJar,
                )
                LatestNote(state)
                FloveButton(
                    text = stringResource(R.string.us_appreciate, state.partnerName),
                    onClick = onAppreciate,
                    modifier = Modifier.fillMaxWidth(),
                    variant = FloveButtonVariant.Soft,
                    leadingIcon = FloveIcons.Heart,
                )
                TogetherSection(state.stats)
            }
        }
        FloveIconButton(
            icon = FloveIcons.Settings,
            contentDescription = stringResource(R.string.us_settings_cd),
            onClick = onOpenSettings,
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(FloveTheme.spacing.s3),
        )
    }
}

/** "Our space": the jar, Premium and settings as three tiles. */
@Composable
private fun SpaceSection(
    state: UsUiState,
    onOpenLetters: () -> Unit,
    onOpenJar: () -> Unit,
    onOpenPremium: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalendar: () -> Unit,
) {
    val colors = FloveTheme.colors
    val notes = state.stats?.notesInJar ?: 0
    SectionHeader(stringResource(R.string.us_space_title))
    val spacing = FloveTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            modifier = Modifier.height(IntrinsicSize.Max),
        ) {
            SpaceTile(
                icon = FloveIcons.Mail,
                tint = colors.peach,
                title = stringResource(R.string.us_tile_letters),
                subtitle = lettersSubtitle(state),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onOpenLetters,
            )
            SpaceTile(
                icon = FloveIcons.Gift,
                tint = ActivityType.Appreciation.color,
                title = stringResource(R.string.us_tile_jar),
                subtitle = pluralStringResource(R.plurals.us_tile_jar_notes, notes, notes),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onOpenJar,
            )
            SpaceTile(
                icon = FloveIcons.Crown,
                tint = colors.peach,
                title = stringResource(R.string.us_tile_premium),
                subtitle =
                    stringResource(
                        if (state.premium) R.string.us_tile_premium_active else R.string.us_tile_premium_offer,
                    ),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = onOpenPremium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
            SpaceTile(
                icon = FloveIcons.CalendarHeart,
                tint = ActivityType.Calendar.color,
                title = stringResource(R.string.us_tile_calendar),
                subtitle = stringResource(R.string.us_tile_calendar_hint),
                modifier = Modifier.weight(1f),
                onClick = onOpenCalendar,
            )
            SpaceTile(
                icon = FloveIcons.Settings,
                tint = colors.text2,
                title = stringResource(R.string.us_tile_settings),
                subtitle = stringResource(R.string.us_tile_settings_hint),
                modifier = Modifier.weight(1f),
                onClick = onOpenSettings,
            )
            Spacer(Modifier.weight(1f))
        }
    }
}

/** The Letters tile's line: how many are ready to open for me, else how many are still sealed, else an invitation. */
@Composable
private fun lettersSubtitle(state: UsUiState): String =
    when {
        state.lettersReady > 0 -> stringResource(R.string.us_tile_letters_ready, state.lettersReady)
        state.lettersSealed > 0 -> stringResource(R.string.us_tile_letters_sealed, state.lettersSealed)
        else -> stringResource(R.string.us_tile_letters_none)
    }

/** "Together so far": the things done and the answers matched, all time. */
@Composable
private fun TogetherSection(stats: CoupleStats?) {
    SectionHeader(stringResource(R.string.us_together_title))
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        StatTile(
            value = ((stats?.questionsRevealed ?: 0) + (stats?.daysRatedTogether ?: 0)).toString(),
            caption = stringResource(R.string.us_stat_things),
            modifier = Modifier.weight(1f),
        )
        StatTile(
            value = "${stats?.answersMatched ?: 0}/${stats?.answersCompared ?: 0}",
            caption = stringResource(R.string.us_stat_matched),
            modifier = Modifier.weight(1f),
            accent = FloveTheme.colors.mint,
        )
    }
}

@Composable
private fun headerSubtitle(
    state: UsUiState,
    dateFormat: DateTimeFormatter,
): String? {
    val since = state.togetherSince ?: return null
    val days = state.daysTogether ?: return null
    return pluralStringResource(R.plurals.us_header_subtitle, days.toInt(), days.toInt(), since.format(dateFormat))
}

/**
 * The shared streak in the warm card (14-us.html `.streak`): the flame tile, the count, the freezes left as a pill, the
 * hint for today and the week strip.
 */
@Composable
private fun StreakCard(
    streak: StreakState,
    partnerName: String,
) {
    val hint = UsLogic.hint(streak.today)
    val hintText =
        when (hint) {
            StreakHint.Keep -> stringResource(R.string.us_hint_keep)
            StreakHint.WaitingForPartner -> stringResource(R.string.us_hint_waiting_partner, partnerName)
            StreakHint.WaitingForMe -> stringResource(R.string.us_hint_waiting_me, partnerName)
            StreakHint.Counted -> stringResource(R.string.us_hint_counted)
        }
    val week = UsLogic.week(streak)
    FloveCard(Modifier.fillMaxWidth(), variant = FloveCardVariant.Warm) {
        Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
            WarmIconTile(FloveIcons.Flame, contentDescription = stringResource(R.string.us_streak_card_cd))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
                Text(
                    if (streak.current > 0) {
                        pluralStringResource(R.plurals.us_streak_title, streak.current, streak.current)
                    } else {
                        stringResource(R.string.us_streak_none)
                    },
                    style = FloveTheme.type.heading,
                    color = FloveTheme.colors.text,
                )
                Text(hintText, style = FloveTheme.type.caption, color = FloveTheme.colors.text2)
                StreakWeek(week, modifier = Modifier.padding(top = FloveTheme.spacing.s1))
                FlovePill(
                    text = pluralStringResource(R.plurals.us_freezes_left, streak.freezesLeft, streak.freezesLeft),
                    tone = FlovePillTone.Neutral,
                    icon = FloveIcons.Snowflake,
                    iconTint = FloveTheme.colors.sky,
                )
            }
        }
    }
}

/** The newest note the partner wrote me, or a line that the jar is still empty. */
@Composable
private fun LatestNote(state: UsUiState) {
    val note = state.latestNote
    FloveCard(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
        ) {
            IconTile(FloveIcons.Gift, tint = ActivityType.Appreciation.color, large = true)
            if (note == null) {
                Text(
                    stringResource(R.string.us_jar_latest_none),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
                    Text(
                        note.body,
                        style = FloveTheme.type.small,
                        color = FloveTheme.colors.text,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(
                            R.string.us_jar_note_from,
                            state.partnerName,
                            UsLogic.noteDayLabel(note.day, state.today ?: note.day),
                        ),
                        style = FloveTheme.type.caption,
                        color = FloveTheme.colors.text3,
                    )
                }
            }
        }
    }
}

/** Registers the Us tab's root destination with the app's Navigation 3 host. */
fun EntryProviderScope<NavKey>.usEntry(
    onOpenLetters: () -> Unit = {},
    onOpenJar: () -> Unit = {},
    onOpenPremium: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
) {
    entry<UsKey> {
        UsRoute(
            onOpenLetters = onOpenLetters,
            onOpenJar = onOpenJar,
            onOpenPremium = onOpenPremium,
            onOpenSettings = onOpenSettings,
            onOpenCalendar = onOpenCalendar,
        )
    }
}
