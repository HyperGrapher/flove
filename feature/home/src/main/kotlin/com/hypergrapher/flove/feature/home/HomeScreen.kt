package com.hypergrapher.flove.feature.home

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FloveTabBarDefaults
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.FloveToastState
import com.hypergrapher.flove.core.designsystem.HeartBurst
import com.hypergrapher.flove.core.designsystem.HeroHeart
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.nav.HomeKey
import com.hypergrapher.flove.core.notifications.NotificationPermissions
import com.hypergrapher.flove.feature.memories.OnThisDayCard
import com.hypergrapher.flove.feature.rituals.AppreciationSheet
import com.hypergrapher.flove.feature.rituals.FeelingSheet
import kotlinx.coroutines.launch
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
    showNotificationPrompt: Boolean = false,
    notificationDeniedForGood: Boolean = false,
    onAllowNotifications: () -> Unit = {},
    onLaterNotifications: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenTonight: () -> Unit = {},
    onOpenUs: () -> Unit = {},
    onOpenMemory: (String) -> Unit = {},
    comingUp: ComingUpUiState = ComingUpUiState(),
    comingUpActions: ComingUpActions = ComingUpActions(),
    onNudge: () -> Unit = {},
    onAppreciate: () -> Unit = {},
    onShareFeeling: () -> Unit = {},
    onAskHow: () -> Unit = {},
    /** False in screenshot tests: the hearts stand still. */
    animate: Boolean = true,
) {
    val spacing = FloveTheme.spacing
    val colors = FloveTheme.colors
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) }
    val scroll = rememberScrollState()
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen)
                .padding(top = spacing.s8, bottom = FloveTabBarDefaults.contentBottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            HomeHero(
                state = state,
                dateFormat = dateFormat,
                onNudge = onNudge,
                onOpenUs = onOpenUs,
                pulse =
                    animate && scroll.value < PULSE_SCROLL_LIMIT,
            )
            TodayCard(state.today, state.partnerName, onOpenQuestions)
            state.onThisDay?.let { memory ->
                OnThisDayCard(
                    memory = memory,
                    photoUrl = state.onThisDayPhoto,
                    onClick = { onOpenMemory(memory.id) },
                )
            }
            RitualCards(
                state = state,
                onOpenTonight = onOpenTonight,
                onNudge = onNudge,
                onAppreciate = onAppreciate,
                onShareFeeling = onShareFeeling,
                onAskHow = onAskHow,
                animate = animate,
            )
            ComingUpSection(comingUp, state.partnerName, comingUpActions)
            if (showNotificationPrompt) {
                NotificationPromptCard(
                    partnerName = state.partnerName,
                    onAllow = onAllowNotifications,
                    onLater = onLaterNotifications,
                    deniedForGood = notificationDeniedForGood,
                )
            }
            Text(
                stringResource(R.string.home_coming_soon_hint),
                style = FloveTheme.type.small,
                color = colors.text3,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = spacing.s6),
            )
        }
        HomeMenu(onOpenPremium, onOpenNotifications, Modifier.align(Alignment.TopEnd).statusBarsPadding())
        HeartBurst(trigger = burstTrigger, modifier = Modifier.padding(top = spacing.s8))
    }
}

/** The temporary overflow menu (Settings arrives in M16): Premium for everybody, notification settings. */
@Composable
private fun HomeMenu(
    onOpenPremium: () -> Unit,
    onOpenNotifications: () -> Unit,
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
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.home_menu_notifications),
                        style = FloveTheme.type.label,
                        color = colors.text,
                    )
                },
                leadingIcon = { Icon(FloveIcons.Bell, contentDescription = null, tint = colors.text2) },
                onClick = {
                    open = false
                    onOpenNotifications()
                },
            )
        }
    }
}

/** The couple's header: both avatars, the hero heart that nudges the partner, names and days together. */
@Composable
private fun HomeHero(
    state: HomeUiState,
    dateFormat: DateTimeFormatter,
    onNudge: () -> Unit,
    onOpenUs: () -> Unit,
    pulse: Boolean,
) {
    val colors = FloveTheme.colors
    val spacing = FloveTheme.spacing
    // the hero heart sits between the avatars, joined by a line; one tap buzzes the partner (M09, review M7)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = spacing.s4)
            .drawBehind {
                val inset = AvatarSize.Xl.size.toPx() / 2
                val y = size.height / 2
                drawLine(
                    brush =
                        Brush.horizontalGradient(
                            listOf(colors.indigo.copy(alpha = 0.8f), colors.rose.copy(alpha = 0.8f)),
                        ),
                    start = Offset(inset, y),
                    end = Offset(size.width - inset, y),
                    strokeWidth = 2.dp.toPx(),
                )
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(state.myName, size = AvatarSize.Xl, tone = AvatarTone.Me, image = state.myAvatar.toAvatarImage())
        HeroHeart(
            contentDescription = stringResource(R.string.home_thinking_action, state.partnerName),
            onClick = onNudge,
            pulse = pulse,
        )
        Avatar(
            state.partnerName,
            size = AvatarSize.Xl,
            tone = AvatarTone.Partner,
            image = state.partnerAvatar.toAvatarImage(),
        )
    }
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
    // the shared streak: the flame and the count; a tap opens the Us tab (M10)
    state.streakCurrent?.let { count ->
        FlovePill(
            text =
                if (count > 0) {
                    pluralStringResource(R.plurals.home_streak, count, count)
                } else {
                    stringResource(R.string.home_streak_start)
                },
            modifier = Modifier.padding(top = spacing.s1),
            icon = FloveIcons.Flame,
            iconTint = colors.peach,
            onClick = onOpenUs,
        )
    }
}

/** The nudge toast texts, read in composition so the effect never looks up resources itself. */
private const val PULSE_SCROLL_LIMIT = 500

private data class NudgeTexts(
    val sent: String,
    val tooSoon: String,
    val limit: String,
    val failed: String,
)

/** A push or link that asks for the feeling sheet opens it once (`flove://open/feeling`). */
@Composable
private fun FeelingSheetRequest(
    viewModel: HomeViewModel,
    onOpen: () -> Unit,
) {
    val requested by viewModel.feelingSheetRequested.collectAsStateWithLifecycle()
    LaunchedEffect(requested) {
        if (requested) {
            onOpen()
            viewModel.consumeFeelingSheetRequest()
        }
    }
}

@Composable
fun HomeRoute(
    onOpenQuestions: () -> Unit,
    onOpenPremium: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenTonight: () -> Unit = {},
    onOpenUs: () -> Unit = {},
    onOpenMemory: (String) -> Unit = {},
    comingUpActions: ComingUpActions = ComingUpActions(),
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val burst by viewModel.burst.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val toast = rememberFloveToastState()
    val scope = rememberCoroutineScope()
    var appreciating by rememberSaveable { mutableStateOf(false) }
    var feeling by rememberSaveable { mutableStateOf(false) }
    FeelingSheetRequest(viewModel) { feeling = true }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    val appreciationSentText = stringResource(R.string.home_appreciation_sent, state.partnerName)
    NudgeToasts(viewModel, state.partnerName, toast)
    AskToasts(viewModel, state.partnerName, toast)
    val sharedText = stringResource(R.string.home_feeling_shared, state.partnerName)
    var allowed by remember { mutableStateOf(NotificationPermissions.allowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = NotificationPermissions.allowed(context) }
    // The pre-prompt is asked once per session: "Not now" hides it until the app restarts.
    var dismissed by rememberSaveable { mutableStateOf(false) }
    // After a second denial Android stops asking: the pre-prompt then sends the user to the system settings (L9).
    var deniedForGood by rememberSaveable { mutableStateOf(false) }
    val activity = context.findActivity()
    val askPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            allowed = NotificationPermissions.allowed(context)
            if (!granted && activity != null &&
                !activity.shouldShowRequestPermissionRationale(NotificationPermissions.RUNTIME_PERMISSION)
            ) {
                deniedForGood = true
            }
        }
    Box(modifier.fillMaxSize()) {
        HomeContent(
            state,
            Modifier,
            burstTrigger = burst,
            onOpenQuestions = onOpenQuestions,
            onOpenPremium = onOpenPremium,
            showNotificationPrompt =
                NotificationPermissions.needsRuntimeRequest && !allowed && !dismissed && state.partnerName.isNotBlank(),
            notificationDeniedForGood = deniedForGood,
            onAllowNotifications = {
                if (deniedForGood) {
                    context.startActivity(NotificationPermissions.settingsIntent(context))
                } else {
                    askPermission.launch(NotificationPermissions.RUNTIME_PERMISSION)
                }
            },
            onLaterNotifications = { dismissed = true },
            onOpenNotifications = onOpenNotifications,
            onOpenTonight = onOpenTonight,
            onOpenUs = onOpenUs,
            onOpenMemory = onOpenMemory,
            comingUp = rememberComingUp(),
            comingUpActions = comingUpActions,
            onNudge = viewModel::sendNudge,
            onAppreciate = { appreciating = true },
            onShareFeeling = { feeling = true },
            onAskHow = viewModel::askFeeling,
        )
        if (feeling) {
            FeelingSheet(
                onDismiss = { feeling = false },
                onShared = {
                    feeling = false
                    scope.launch { toast.show(sharedText) }
                },
            )
        }
        if (appreciating) {
            AppreciationSheet(
                onDismiss = { appreciating = false },
                onSent = {
                    appreciating = false
                    scope.launch { toast.show(appreciationSentText) }
                },
                onOpenPremium = onOpenPremium,
            )
        }
        FloveToastHost(toast)
    }
}

/** "Ask how they are": a gentle toast for the answer, also when the question was asked a moment ago. */
@Composable
private fun AskToasts(
    viewModel: HomeViewModel,
    partnerName: String,
    toast: FloveToastState,
) {
    val asked = stringResource(R.string.home_feeling_asked, partnerName)
    val tooSoon = stringResource(R.string.home_feeling_ask_too_soon)
    val failed = stringResource(R.string.home_feeling_ask_failed)
    val current by rememberUpdatedState(Triple(asked, tooSoon, failed))
    LaunchedEffect(viewModel) {
        viewModel.askFeedback.collect { feedback ->
            toast.show(
                when (feedback) {
                    AskFeedback.Asked -> current.first
                    AskFeedback.TooSoon -> current.second
                    AskFeedback.Failed -> current.third
                },
            )
        }
    }
}

/** Shows the result of a nudge as a toast; a sent nudge also vibrates the phone briefly. */
@Composable
private fun NudgeToasts(
    viewModel: HomeViewModel,
    partnerName: String,
    toast: FloveToastState,
) {
    val haptic = LocalHapticFeedback.current
    val texts =
        NudgeTexts(
            sent = stringResource(R.string.home_nudge_sent, partnerName),
            tooSoon = stringResource(R.string.home_nudge_too_soon),
            limit = stringResource(R.string.home_nudge_limit),
            failed = stringResource(R.string.home_nudge_failed),
        )
    val current by rememberUpdatedState(texts)
    LaunchedEffect(viewModel) {
        viewModel.nudgeFeedback.collect { feedback ->
            val text =
                when (feedback) {
                    NudgeFeedback.Sent -> {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        current.sent
                    }

                    NudgeFeedback.TooSoon -> {
                        current.tooSoon
                    }

                    NudgeFeedback.DailyLimit -> {
                        current.limit
                    }

                    NudgeFeedback.Failed -> {
                        current.failed
                    }
                }
            toast.show(text)
        }
    }
}

/** Registers this tab's root destination with the app's Navigation 3 host. */
fun EntryProviderScope<NavKey>.homeEntry(
    onOpenQuestions: () -> Unit,
    onOpenPremium: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenTonight: () -> Unit = {},
    onOpenUs: () -> Unit = {},
    onOpenMemory: (String) -> Unit = {},
    comingUpActions: ComingUpActions = ComingUpActions(),
) {
    entry<HomeKey> {
        HomeRoute(
            onOpenQuestions = onOpenQuestions,
            onOpenPremium = onOpenPremium,
            onOpenNotifications = onOpenNotifications,
            onOpenTonight = onOpenTonight,
            onOpenUs = onOpenUs,
            onOpenMemory = onOpenMemory,
            comingUpActions = comingUpActions,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
