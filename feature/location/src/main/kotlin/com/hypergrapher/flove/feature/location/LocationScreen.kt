package com.hypergrapher.flove.feature.location

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.ChoiceCard
import com.hypergrapher.flove.core.designsystem.ConsentAnswer
import com.hypergrapher.flove.core.designsystem.ConsentFaces
import com.hypergrapher.flove.core.designsystem.ConsentPerson
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveSwitch
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.location.LocationAccess
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharingState

/** What the location screen does. */
class LocationActions(
    val onBack: () -> Unit = {},
    val onYes: () -> Unit = {},
    val onNo: () -> Unit = {},
    val onRemind: () -> Unit = {},
    val onPause: (Boolean) -> Unit = {},
    val onMode: (ShareMode) -> Unit = {},
    val onAllow: () -> Unit = {},
    val onWakePlaces: () -> Unit = {},
    val onNotifications: () -> Unit = {},
    val onAddPlace: () -> Unit = {},
    val onPlace: (String) -> Unit = {},
    val onSwitchPlace: (Place, Boolean) -> Unit = { _, _ -> },
    val onOpenMap: () -> Unit = {},
    val onOpenPremium: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** What this phone does not let Flove do, and what the buttons for it can still reach. */
data class PhoneLimits(
    /** Location was refused for good: only the settings help. */
    val blocked: Boolean = false,
    /** "Allow all the time" was. */
    val alwaysBlocked: Boolean = false,
    /** Always sharing goes on, but its notification cannot be seen. */
    val notificationsOff: Boolean = false,
)

/** Which sheet is open. */
private enum class LocationSheet { None, Places, Always, Stop }

@Suppress("LongMethod") // the wiring of one screen: permissions, actions and its three sheets
@Composable
fun LocationRoute(
    onBack: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenPlace: (String?) -> Unit,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LocationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = rememberFloveToastState()
    val resources = LocalResources.current
    var sheet by rememberSaveable { mutableStateOf(LocationSheet.None) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    LaunchedEffect(viewModel) { viewModel.note.collect { toast.show(resources.getString(it.text)) } }
    val ask =
        rememberPermissionAsk(
            state.permission,
            onPosition = { granted ->
                viewModel.onPermissionAnswer()
                if (granted && !state.location.me.consented) viewModel.sayYes()
            },
            onAlways = {
                if (sheet == LocationSheet.Always) viewModel.onAlwaysAnswer() else viewModel.onPermissionAnswer()
                sheet = LocationSheet.None
            },
        )
    // always sharing shows a notification, so Android 13 is asked first (review M20 L5)
    val notifications = rememberNotificationAsk(ask.always)
    val actions =
        LocationActions(
            onBack = onBack,
            onYes = { if (state.permission.access == LocationAccess.None) ask.position() else viewModel.sayYes() },
            onNo = {
                if (state.location.sharing ==
                    SharingState.OnlyPartner
                ) {
                    viewModel.sayNo()
                } else {
                    sheet = LocationSheet.Stop
                }
            },
            onRemind = viewModel::remind,
            onPause = viewModel::pause,
            onMode = { if (it == ShareMode.Always) sheet = LocationSheet.Always else viewModel.setMode(it) },
            onAllow = ask.position,
            // refused for good: the button leads to the settings, not around in a circle (review M20 L6)
            onWakePlaces = { if (ask.alwaysBlocked) ask.always() else sheet = LocationSheet.Places },
            onNotifications = notifications.turnOn,
            onAddPlace = { onOpenPlace(null) },
            onPlace = onOpenPlace,
            onSwitchPlace = viewModel::switchPlace,
            onOpenMap = onOpenMap,
            onOpenPremium = onOpenPremium,
            onRetry = viewModel::refresh,
        )
    Box(modifier.fillMaxSize()) {
        LocationContent(state, actions, limits = PhoneLimits(ask.blocked, ask.alwaysBlocked, notifications.off))
        FloveToastHost(toast, accent = ActivityType.Location.color)
    }
    when (sheet) {
        LocationSheet.None -> {
            Unit
        }

        LocationSheet.Stop -> {
            FloveBottomSheet({ sheet = LocationSheet.None }) {
                StopContent(
                    state.people.partnerName,
                    onStop = {
                        viewModel.sayNo()
                        sheet = LocationSheet.None
                    },
                    onKeep = { sheet = LocationSheet.None },
                )
            }
        }

        LocationSheet.Always -> {
            FloveBottomSheet({ sheet = LocationSheet.None }, accent = ActivityType.Location.color) {
                AlwaysContent(
                    state.people.partnerName,
                    asks = !state.permission.always,
                    onContinue = notifications.first,
                    onLater = { sheet = LocationSheet.None },
                )
            }
        }

        LocationSheet.Places -> {
            FloveBottomSheet({ sheet = LocationSheet.None }, accent = ActivityType.Location.color) {
                PlacesPermissionContent(
                    state.people.partnerName,
                    onContinue = ask.always,
                    onLater = { sheet = LocationSheet.None },
                )
            }
        }
    }
}

/** Location without its view model (mockup `16-location.html`). */
@Composable
fun LocationContent(
    state: LocationUiState,
    actions: LocationActions,
    modifier: Modifier = Modifier,
    limits: PhoneLimits = PhoneLimits(),
    scroll: ScrollState = rememberScrollState(),
) {
    val spacing = FloveTheme.spacing
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg).statusBarsPadding()) {
        FloveTopBar(
            stringResource(R.string.location_title),
            scrolled = scroll.isScrolledPastTopBarThreshold(),
            onBack = actions.onBack,
            actions = {
                FlovePill(
                    stringResource(R.string.location_premium),
                    Modifier.padding(end = spacing.s3),
                    FlovePillTone.Premium,
                    FloveIcons.Crown,
                )
            },
        )
        when {
            state.failed -> {
                LoadFailed(actions.onRetry)
            }

            !state.loaded -> {
                Unit
            }

            else -> {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(scroll)
                        .padding(horizontal = spacing.screen)
                        .padding(bottom = spacing.s6),
                    verticalArrangement = Arrangement.spacedBy(spacing.s3),
                ) {
                    Intro(state)
                    ConsentCard(state, actions)
                    WaitingLine(state.waiting, state.people.partnerName)
                    if (state.premium) Sharing(state, actions, limits)
                    Promise(state.people.partnerName)
                    if (state.premium && state.location.me.consented) {
                        FloveButton(
                            stringResource(R.string.location_stop),
                            actions.onNo,
                            Modifier.fillMaxWidth(),
                            FloveButtonVariant.Ghost,
                        )
                    }
                }
                NextStep(state, actions)
            }
        }
    }
}

@Composable
private fun LoadFailed(onRetry: () -> Unit) {
    EmptyState(
        stringResource(R.string.location_failed_title),
        stringResource(R.string.location_failed_body),
        image = { SceneArt(Scene.Cloud, size = FloveTheme.sizes.sceneEmpty) },
        action = {
            FloveButton(stringResource(R.string.location_retry), onRetry, variant = FloveButtonVariant.Soft)
        },
    )
}

@Composable
private fun Intro(state: LocationUiState) {
    val c = FloveTheme.colors
    val sharing = state.location.sharing
    val partner = state.people.partnerName
    val (title, body) =
        when {
            !state.premium || sharing == SharingState.Off -> {
                R.string.location_off_title to R.string.location_off_body
            }

            sharing == SharingState.OnlyMe -> {
                R.string.location_me_title to R.string.location_me_body
            }

            sharing == SharingState.OnlyPartner -> {
                R.string.location_partner_title to R.string.location_partner_body
            }

            sharing == SharingState.Both -> {
                R.string.location_both_title to R.string.location_both_body
            }

            sharing == SharingState.PausedByMe -> {
                R.string.location_paused_me_title to R.string.location_paused_me_body
            }

            else -> {
                R.string.location_paused_partner_title to R.string.location_paused_partner_body
            }
        }
    Column(
        Modifier.fillMaxWidth().cardIn(0),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        // on a short phone the two faces matter more than the picture
        val short = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP
        SceneArt(Scene.Pins, size = if (short) FloveTheme.sizes.sceneCard else FloveTheme.sizes.sceneEmpty)
        Text(
            stringResource(title, partner),
            style = FloveTheme.type.title,
            color = c.text,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(body, partner),
            style = FloveTheme.type.body,
            color = c.text2,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ConsentCard(
    state: LocationUiState,
    actions: LocationActions,
) {
    val c = FloveTheme.colors
    val me = state.location.me
    val partner = state.location.partner
    val sharing = state.location.sharing
    val accent =
        when (sharing) {
            SharingState.Both -> c.mint
            SharingState.PausedByMe, SharingState.PausedByPartner -> c.amber
            else -> c.sky
        }
    FloveCard(
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2).cardIn(1),
        FloveCardVariant.Large,
        accent = accent,
    ) {
        ConsentFaces(
            ConsentPerson(
                stringResource(R.string.location_you),
                me.answer(waiting = false),
                status(me, waiting = false, state),
                state.people.myAvatar.toAvatarImage(),
                initial =
                    state.people.myName
                        .take(1)
                        .uppercase(),
            ),
            ConsentPerson(
                state.people.partnerName,
                partner.answer(waiting = me.consented),
                status(partner, waiting = me.consented, state),
                state.people.partnerAvatar.toAvatarImage(),
            ),
        )
    }
    val animate = rememberAnimationsEnabled()
    AnimatedVisibility(
        state.premium && sharing == SharingState.OnlyMe,
        enter = if (animate) fadeIn() + expandVertically() else EnterTransition.None,
        exit = if (animate) fadeOut() + shrinkVertically() else ExitTransition.None,
    ) {
        FloveButton(
            stringResource(R.string.location_remind, state.people.partnerName),
            actions.onRemind,
            Modifier.fillMaxWidth(),
            FloveButtonVariant.Tonal,
            leadingIcon = FloveIcons.BellRing,
            enabled = !state.busy,
        )
    }
}

private fun LocationSide.answer(waiting: Boolean) =
    when {
        consented && paused -> ConsentAnswer.Paused
        consented -> ConsentAnswer.Yes
        waiting -> ConsentAnswer.Waiting
        else -> ConsentAnswer.Open
    }

@Composable
private fun status(
    side: LocationSide,
    waiting: Boolean,
    state: LocationUiState,
): String {
    val asked = state.location.me.askedAt
    return when (side.answer(waiting)) {
        ConsentAnswer.Yes -> {
            stringResource(R.string.location_said_yes)
        }

        ConsentAnswer.Paused -> {
            stringResource(R.string.location_paused)
        }

        ConsentAnswer.Waiting -> {
            asked?.let { stringResource(R.string.location_asked, agoText(it, state.now)) }
                ?: stringResource(R.string.location_not_yet)
        }

        ConsentAnswer.Open -> {
            stringResource(R.string.location_not_yet)
        }
    }
}

/** What there is to set once I said yes. */
@Composable
private fun ColumnScope.Sharing(
    state: LocationUiState,
    actions: LocationActions,
    limits: PhoneLimits,
) {
    val blocked = limits.blocked
    val me = state.location.me
    val partner = state.people.partnerName
    if (state.blind || blocked) {
        Hint(
            FloveIcons.LocateFixed,
            stringResource(R.string.location_denied_title),
            stringResource(if (blocked) R.string.location_denied_settings_body else R.string.location_denied_body),
            stringResource(if (blocked) R.string.location_open_settings else R.string.location_allow),
            actions.onAllow,
        )
    } else if (me.consented && state.permission.access == LocationAccess.Rough) {
        Hint(
            FloveIcons.LocateFixed,
            stringResource(R.string.location_rough_title),
            stringResource(R.string.location_rough_body, partner),
            stringResource(R.string.location_rough_action),
            actions.onAllow,
        )
    }
    if (me.consented) {
        ListGroup {
            ListRow(
                stringResource(R.string.location_pause),
                icon = FloveIcons.Pause,
                tint = FloveTheme.colors.amber,
                subtitle = stringResource(R.string.location_pause_hint, partner),
                divider = false,
                onClick = { actions.onPause(!me.paused) },
                trailing = { FloveSwitch(me.paused, actions.onPause, enabled = !state.busy) },
            )
        }
        Modes(state, actions, limits)
    }
    if (state.placesAsleep) {
        Hint(
            FloveIcons.MapPin,
            stringResource(R.string.places_asleep_title, partner),
            stringResource(R.string.places_asleep_body, partner),
            stringResource(
                if (limits.alwaysBlocked) R.string.location_open_settings else R.string.places_asleep_action,
            ),
            actions.onWakePlaces,
        )
    }
    if (state.location.sharing.bothSaidYes && state.location.placesEnabled) Places(state, actions)
}

/** How I share. My choice only; what my partner chose is said below, so an old spot on the map has a reason. */
@Composable
private fun Modes(
    state: LocationUiState,
    actions: LocationActions,
    limits: PhoneLimits,
) {
    val me = state.location.me
    val partner = state.people.partnerName
    val chosen = me.modeAt(state.now)
    val until = me.tripUntil?.takeIf { me.onTrip(state.now) }
    Column(Modifier.padding(top = FloveTheme.spacing.s3)) {
        SectionHeader(stringResource(R.string.location_mode_title))
        Text(
            if (state.location.partner.consented) {
                stringResource(
                    R.string.location_mode_partner,
                    partner,
                    stringResource(
                        state.location.partner
                            .modeAt(state.now)
                            .label(),
                    ),
                )
            } else {
                stringResource(R.string.location_mode_mine, partner)
            },
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
        )
    }
    ModeCard(ShareMode.Always, chosen, stringResource(R.string.location_mode_always_hint), FloveIcons.Repeat, actions)
    if (state.alwaysAsleep) {
        Hint(
            FloveIcons.LocateFixed,
            stringResource(R.string.always_asleep_title),
            stringResource(R.string.always_asleep_body),
            stringResource(
                if (limits.alwaysBlocked) R.string.location_open_settings else R.string.always_asleep_action,
            ),
            { actions.onMode(ShareMode.Always) },
        )
    } else if (limits.notificationsOff && chosen == ShareMode.Always) {
        Hint(
            FloveIcons.Bell,
            stringResource(R.string.always_unseen_title),
            stringResource(R.string.always_unseen_body),
            stringResource(R.string.always_unseen_action),
            actions.onNotifications,
        )
    }
    ModeCard(
        ShareMode.Live,
        chosen,
        stringResource(R.string.location_mode_live_hint, partner),
        FloveIcons.MapPinned,
        actions,
    )
    ModeCard(
        ShareMode.OnMyWay,
        chosen,
        when {
            until == null -> {
                stringResource(R.string.location_mode_trip_hint, partner)
            }

            else -> {
                val after = me.modeAfter
                if (after == null) {
                    stringResource(R.string.location_mode_trip_running, clockText(until))
                } else {
                    stringResource(
                        R.string.location_mode_trip_running_after,
                        clockText(until),
                        stringResource(after.label()),
                    )
                }
            }
        },
        FloveIcons.Navigation,
        actions,
    )
}

@Composable
private fun ModeCard(
    mode: ShareMode,
    chosen: ShareMode,
    hint: String,
    icon: ImageVector,
    actions: LocationActions,
) = ChoiceCard(
    stringResource(mode.label()),
    hint,
    mode == chosen,
    { if (mode != chosen) actions.onMode(mode) },
    icon = icon,
)

@Composable
private fun Places(
    state: LocationUiState,
    actions: LocationActions,
) {
    val places = state.location.places
    val sky = ActivityType.Location.color
    SectionHeader(stringResource(R.string.places_title), Modifier.padding(top = FloveTheme.spacing.s3))
    Text(
        stringResource(R.string.places_private, state.people.partnerName),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
    )
    ListGroup {
        places.forEach { place ->
            ListRow(
                place.name,
                icon = place.picture.image(),
                tint = if (place.active) sky else FloveTheme.colors.text3,
                subtitle = stringResource(R.string.places_row, place.radiusM),
                divider = places.last() != place || places.size < Place.MAX,
                onClick = { actions.onPlace(place.id) },
                trailing = {
                    FloveSwitch(place.active, { actions.onSwitchPlace(place, it) }, enabled = !state.busy)
                },
            )
        }
        if (places.size < Place.MAX) {
            ListRow(
                stringResource(R.string.places_add),
                icon = FloveIcons.Plus,
                tint = sky,
                subtitle =
                    if (places.isEmpty()) {
                        stringResource(R.string.places_add_first, state.people.partnerName)
                    } else {
                        stringResource(R.string.places_count, places.size, Place.MAX)
                    },
                divider = false,
                onClick = actions.onAddPlace,
            )
        }
    }
}

/** Something the phone has to allow, with the button for it. */
@Composable
private fun Hint(
    icon: ImageVector,
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
) {
    val c = FloveTheme.colors
    FloveCard(Modifier.fillMaxWidth(), accent = c.amber, edge = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
            IconTile(icon, tint = c.amber)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
                Text(title, style = FloveTheme.type.label, color = c.text)
                Text(body, style = FloveTheme.type.small, color = c.text2)
                FloveButton(
                    action,
                    onAction,
                    Modifier.padding(top = FloveTheme.spacing.s2),
                    FloveButtonVariant.Soft,
                    FloveButtonSize.Small,
                )
            }
        }
    }
}

/** The promise, in plain words (docs/design/06-location.md §1). */
@Composable
private fun Promise(partner: String) {
    val c = FloveTheme.colors
    SectionHeader(stringResource(R.string.promise_title), Modifier.padding(top = FloveTheme.spacing.s3))
    FloveCard(Modifier.fillMaxWidth(), FloveCardVariant.Large, accent = c.violet) {
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
            Rule(
                FloveIcons.Eye,
                c.mint,
                stringResource(R.string.promise_see),
                stringResource(R.string.promise_see_body),
            )
            Rule(
                FloveIcons.History,
                c.sky,
                stringResource(R.string.promise_history),
                stringResource(R.string.promise_history_body),
            )
            Rule(
                FloveIcons.MapPin,
                c.violet2,
                stringResource(R.string.promise_places),
                stringResource(R.string.promise_places_body, partner),
            )
            Rule(
                FloveIcons.Pause,
                c.rose,
                stringResource(R.string.promise_pause),
                stringResource(R.string.promise_pause_body, partner),
            )
            Rule(
                FloveIcons.BatteryLow,
                c.amber,
                stringResource(R.string.promise_battery),
                stringResource(R.string.promise_battery_body),
            )
        }
    }
}

@Composable
private fun Rule(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        IconTile(icon, tint = tint, compact = true)
        Column(Modifier.weight(1f)) {
            Text(title, style = FloveTheme.type.label, color = FloveTheme.colors.text)
            Text(body, style = FloveTheme.type.small, color = FloveTheme.colors.text2)
        }
    }
}

/** The one thing to do next, always in reach. */
@Composable
private fun NextStep(
    state: LocationUiState,
    actions: LocationActions,
) {
    val sharing = state.location.sharing
    val spacing = FloveTheme.spacing
    if (state.premium && sharing == SharingState.OnlyMe) return
    Column(
        Modifier
            .fillMaxWidth()
            .background(FloveTheme.colors.bg)
            .navigationBarsPadding()
            .padding(horizontal = spacing.screen, vertical = spacing.s3),
        verticalArrangement = Arrangement.spacedBy(spacing.s1),
    ) {
        when {
            !state.premium -> {
                FloveButton(
                    stringResource(R.string.location_get_premium),
                    actions.onOpenPremium,
                    Modifier.fillMaxWidth(),
                    FloveButtonVariant.Premium,
                    FloveButtonSize.Large,
                    FloveIcons.Crown,
                )
            }

            sharing.bothSaidYes -> {
                FloveButton(
                    stringResource(R.string.location_open_map),
                    actions.onOpenMap,
                    Modifier.fillMaxWidth(),
                    size = FloveButtonSize.Large,
                    leadingIcon = FloveIcons.MapPinned,
                )
            }

            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
                    if (state.location.asked) {
                        FloveButton(
                            stringResource(R.string.location_not_now),
                            actions.onNo,
                            variant = FloveButtonVariant.Soft,
                            size = FloveButtonSize.Large,
                            enabled = !state.busy,
                        )
                    }
                    FloveButton(
                        stringResource(
                            if (sharing ==
                                SharingState.OnlyPartner
                            ) {
                                R.string.location_yes_too
                            } else {
                                R.string.location_yes
                            },
                        ),
                        actions.onYes,
                        Modifier.weight(1f),
                        size = FloveButtonSize.Large,
                        loading = state.busy,
                        enabled = !state.busy,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.StopContent(
    partner: String,
    onStop: () -> Unit,
    onKeep: () -> Unit,
) {
    Text(stringResource(R.string.location_stop_title), style = FloveTheme.type.heading, color = FloveTheme.colors.text)
    Text(
        stringResource(R.string.location_stop_body, partner),
        Modifier.padding(top = FloveTheme.spacing.s2),
        style = FloveTheme.type.body,
        color = FloveTheme.colors.text2,
    )
    FloveButton(
        stringResource(R.string.location_stop),
        onStop,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s5),
        FloveButtonVariant.Danger,
    )
    FloveButton(
        stringResource(R.string.location_keep),
        onKeep,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2),
        FloveButtonVariant.Ghost,
    )
}
