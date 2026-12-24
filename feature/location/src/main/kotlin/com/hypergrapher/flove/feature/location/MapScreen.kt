package com.hypergrapher.flove.feature.location

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.GlassSurface
import com.hypergrapher.flove.core.designsystem.LiveDot
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.rememberAnimationsEnabled
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.location.LocationAccess
import com.hypergrapher.flove.core.map.FloveMap
import com.hypergrapher.flove.core.map.FloveMapState
import com.hypergrapher.flove.core.map.MapCircle
import com.hypergrapher.flove.core.map.MapContent
import com.hypergrapher.flove.core.map.MapFace
import com.hypergrapher.flove.core.map.MapInsets
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.location.DistanceText
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.model.location.SharingState
import kotlinx.coroutines.delay
import java.time.Duration

/** What the map screen does. */
class MapActions(
    val onBack: () -> Unit = {},
    val onOpenLocation: () -> Unit = {},
    val onTrip: (Boolean) -> Unit = {},
    val onPause: (Boolean) -> Unit = {},
    val onNudge: () -> Unit = {},
    val onAllow: () -> Unit = {},
)

@Composable
fun MapRoute(
    onBack: () -> Unit,
    onOpenLocation: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MapViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = rememberFloveToastState()
    val resources = LocalResources.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // the subscription of the map lives exactly as long as the map is on screen (§6)
    LaunchedEffect(viewModel, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() } }
    LaunchedEffect(viewModel) { viewModel.note.collect { toast.show(resources.getString(it.text)) } }
    var tripWanted by rememberSaveable { mutableStateOf(false) }
    var explains by rememberSaveable { mutableStateOf(false) }
    val ask =
        rememberPermissionAsk(
            state.permission,
            onPosition = { granted ->
                viewModel.onPermissionAnswer()
                if (granted && tripWanted) viewModel.startTrip()
                tripWanted = false
            },
            onAlways = viewModel::onPermissionAnswer,
        )

    fun setOff() {
        if (state.permission.access == LocationAccess.None) {
            tripWanted = true
            ask.position()
        } else {
            viewModel.startTrip()
        }
    }
    // the trip's own notification is what ends it from outside, so Android 13 is asked first (review M20 L5)
    val notifications = rememberNotificationAsk(::setOff)
    val actions =
        MapActions(
            onBack = onBack,
            onOpenLocation = onOpenLocation,
            onTrip = { on -> if (on) explains = true else viewModel.stopTrip() },
            onPause = viewModel::pause,
            onNudge = viewModel::nudge,
            onAllow = ask.position,
        )
    Box(modifier.fillMaxSize()) {
        MapScreenContent(state, actions)
        FloveToastHost(toast, accent = FloveTheme.colors.sky)
    }
    if (explains) {
        FloveBottomSheet({ explains = false }, accent = ActivityType.Location.color) {
            TripContent(
                state.people.partnerName,
                partnerKnown = state.partnerKnown,
                after = state.modeAfterTrip,
                onStart = {
                    explains = false
                    notifications.first()
                },
                onLater = { explains = false },
            )
        }
    }
}

/** The map without its view model (mockup `17-map.html`): the map fills the screen, everything else floats on it. */
@Composable
fun MapScreenContent(
    state: MapUiState,
    actions: MapActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val map = remember { FloveMapState() }
    val content = mapContent(state)
    var panel by remember { mutableIntStateOf(0) }
    var top by remember { mutableIntStateOf(0) }
    val insets =
        with(density) { MapInsets(top = top.toDp().value.toInt(), bottom = panel.toDp().value.toInt()) }
    // The first look shows us both. After that the map stays where the finger left it, until somebody joins or leaves.
    // The panel grows when the first numbers arrive; until a finger moved the map it makes room for that.
    val who = content.faces.map { it.id }
    var seen by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(who, content.points.isEmpty(), panel) {
        val settled = seen == who && map.touched
        if (panel == 0 || content.points.isEmpty() || settled) return@LaunchedEffect
        // the panel grows step by step: only its last size counts
        if (seen == who) delay(PANEL_REST_MS)
        map.fit(content.points, animate = seen != null)
        seen = who
    }
    Box(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        FloveMap(map, Modifier.fillMaxSize(), content, insets)
        Row(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { top = it.height }
                .statusBarsPadding()
                .padding(horizontal = FloveTheme.spacing.s3, vertical = FloveTheme.spacing.s2),
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassButton { FloveIconButton(FloveIcons.ChevronLeft, stringResource(R.string.map_back), actions.onBack) }
            SharingPill(state)
            Spacer(Modifier.weight(1f))
            if (content.points.isNotEmpty()) {
                GlassButton {
                    FloveIconButton(
                        FloveIcons.LocateFixed,
                        stringResource(R.string.map_center),
                        { map.fit(content.points) },
                    )
                }
            }
        }
        Panel(state, actions, Modifier.align(Alignment.BottomCenter).onSizeChanged { panel = it.height })
    }
}

@Composable
private fun GlassButton(content: @Composable () -> Unit) {
    GlassSurface(Modifier.border(1.dp, FloveTheme.colors.line2, CircleShape), CircleShape) { content() }
}

@Composable
private fun mapContent(state: MapUiState): MapContent {
    val where = state.location
    val people = state.people
    val faces =
        listOfNotNull(
            where.me.position?.let {
                MapFace(
                    "me",
                    people.myName,
                    AvatarTone.Me,
                    it.point,
                    people.myAvatar.toAvatarImage(),
                    live = it.fresh(state),
                )
            },
            where.partner.position?.let {
                MapFace(
                    "partner",
                    people.partnerName,
                    AvatarTone.Partner,
                    it.point,
                    people.partnerAvatar.toAvatarImage(),
                    label = agoText(it.updatedAt, state.now),
                    live = it.fresh(state),
                    told = it.updatedAt,
                )
            },
        )
    val circles =
        where.places.map { MapCircle(it.id, it.name, it.picture.image(), it.point, it.radiusM, it.active) }
    return MapContent(faces, circles)
}

/** Told less than two and a half minutes ago: this is where they are, not where they were. */
private fun SharedPosition.fresh(state: MapUiState) = Duration.between(updatedAt, state.now) < FRESH

private val FRESH: Duration = Duration.ofSeconds(150)
private const val PANEL_REST_MS = 150L

/** Always on screen, so the state is never a secret. */
@Composable
private fun SharingPill(state: MapUiState) {
    val c = FloveTheme.colors
    val sharing = state.location.sharing
    val partner = state.people.partnerName
    val (color, content) =
        when (sharing) {
            SharingState.Both -> c.mint to c.mintText
            SharingState.PausedByMe, SharingState.PausedByPartner -> c.amber to c.amberText
            else -> c.text3 to c.text2
        }
    val text =
        when (sharing) {
            SharingState.Both -> stringResource(R.string.map_pill_both)
            SharingState.PausedByMe -> stringResource(R.string.map_pill_me_paused)
            SharingState.PausedByPartner -> stringResource(R.string.map_pill_partner_paused, partner)
            SharingState.OnlyPartner -> stringResource(R.string.map_pill_only_partner, partner)
            SharingState.OnlyMe -> stringResource(R.string.map_pill_only_you)
            SharingState.Off -> stringResource(R.string.map_pill_off)
        }
    GlassSurface(Modifier.border(1.dp, color.copy(alpha = 0.45f), CircleShape), CircleShape) {
        Row(
            Modifier.padding(horizontal = FloveTheme.spacing.s3, vertical = FloveTheme.spacing.s2),
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveDot(color, pulsing = sharing == SharingState.Both)
            Text(text, style = FloveTheme.type.pill, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Panel(
    state: MapUiState,
    actions: MapActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val shape = RoundedCornerShape(topStart = FloveTheme.radii.x2l, topEnd = FloveTheme.radii.x2l)
    val sharing = state.location.sharing
    val animate = rememberAnimationsEnabled()
    GlassSurface(modifier.fillMaxWidth().border(1.dp, FloveTheme.colors.line2, shape), shape) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (animate) Modifier.animateContentSize() else Modifier)
                .navigationBarsPadding()
                .padding(horizontal = spacing.screen)
                .padding(top = spacing.s5, bottom = spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.s3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(
                    state.people.partnerName
                        .take(1)
                        .uppercase(),
                    tone = AvatarTone.Partner,
                    image = state.people.partnerAvatar.toAvatarImage(),
                )
                val lines = headline(state)
                AnimatedContent(
                    lines,
                    Modifier.weight(1f),
                    transitionSpec = {
                        if (animate) {
                            fadeIn() togetherWith fadeOut()
                        } else {
                            EnterTransition.None togetherWith
                                ExitTransition.None
                        }
                    },
                    label = "headline",
                ) { (title, caption) ->
                    Column {
                        Text(title, style = FloveTheme.type.label, color = FloveTheme.colors.text)
                        Text(caption, style = FloveTheme.type.caption, color = FloveTheme.colors.text2)
                    }
                }
                FloveButton(
                    stringResource(R.string.map_nudge),
                    actions.onNudge,
                    variant = FloveButtonVariant.Soft,
                    size = FloveButtonSize.Small,
                    leadingIcon = FloveIcons.Heart,
                )
            }
            AnimatedVisibility(
                state.location.partner.position != null,
                enter = if (animate) fadeIn() + expandVertically() else EnterTransition.None,
                exit = if (animate) fadeOut() + shrinkVertically() else ExitTransition.None,
            ) { Stats(state) }
            WaitingLine(state.waiting, state.people.partnerName)
            if (sharing.bothSaidYes) PanelButtons(state, actions) else ToConsent(actions)
        }
    }
}

/** What my partner is up to, and since when. */
@Composable
private fun headline(state: MapUiState): Pair<String, String> {
    val partner = state.people.partnerName
    val place = state.partnerPlace
    val position = state.location.partner.position
    return when (state.location.sharing) {
        SharingState.PausedByMe -> {
            stringResource(R.string.map_me_paused) to stringResource(R.string.map_me_paused_hint, partner)
        }

        SharingState.PausedByPartner -> {
            stringResource(R.string.map_partner_paused, partner) to stringResource(R.string.map_partner_paused_hint)
        }

        SharingState.Both -> {
            when {
                state.partnerOnTrip -> {
                    stringResource(R.string.map_partner_trip, partner) to stringResource(R.string.map_partner_trip_hint)
                }

                place != null -> {
                    val since = checkNotNull(state.location.partner.atPlace).since
                    stringResource(R.string.map_partner_at, partner, place.name) to
                        sinceText(since, state.now)
                }

                position != null -> {
                    partner to lastSeen(position, state)
                }

                else -> {
                    val waiting =
                        when (state.location.partner.modeAt(state.now)) {
                            ShareMode.Always -> R.string.map_partner_waiting_always
                            ShareMode.Live -> R.string.map_partner_waiting
                            ShareMode.OnMyWay -> R.string.map_partner_waiting_trip
                        }
                    partner to stringResource(waiting, partner)
                }
            }
        }

        else -> {
            stringResource(R.string.map_not_sharing) to stringResource(R.string.map_not_sharing_hint)
        }
    }
}

/** Where they are, or since when nothing new came and what brings the next spot. */
@Composable
private fun lastSeen(
    position: SharedPosition,
    state: MapUiState,
): String =
    when {
        position.fresh(state) -> {
            stringResource(if (position.rough) R.string.map_partner_rough else R.string.map_partner_here_now)
        }

        state.location.partner.modeAt(state.now) == ShareMode.Live -> {
            stringResource(
                R.string.map_partner_seen_live,
                agoText(position.updatedAt, state.now),
                state.people.partnerName,
            )
        }

        else -> {
            stringResource(R.string.map_partner_seen, agoText(position.updatedAt, state.now))
        }
    }

@Composable
private fun Stats(state: MapUiState) {
    val position = state.location.partner.position ?: return
    val locale = LocalConfiguration.current.locales[0]
    val apart = state.apartM
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        Stat(
            if (apart == null) "–" else DistanceText.of(apart, locale),
            stringResource(R.string.map_apart),
            FloveTheme.colors.rose,
            Modifier.weight(1f),
        )
        Stat(
            shortAgo(position, state),
            stringResource(R.string.map_updated),
            FloveTheme.colors.sky,
            Modifier.weight(1f),
        )
        position.battery?.let {
            Stat(
                stringResource(R.string.map_battery_value, it),
                stringResource(R.string.map_battery),
                if (it <= LOW_BATTERY) FloveTheme.colors.amber else FloveTheme.colors.mint,
                Modifier.weight(1f),
            )
        }
    }
}

/** One number of the panel; smaller than the tiles of Us, because three of them share a phone's width with the map. */
@Composable
private fun Stat(
    value: String,
    caption: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    FloveCard(modifier, accent = accent, padding = FloveTheme.spacing.s3) {
        Column {
            Text(caption, style = FloveTheme.type.caption, color = FloveTheme.colors.text2, maxLines = 1)
            Text(
                value,
                style = FloveTheme.type.section,
                color = FloveTheme.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "now", "5 min", "2 h": the tile's caption already says "Updated". */
@Composable
private fun shortAgo(
    position: SharedPosition,
    state: MapUiState,
): String {
    val past = Duration.between(position.updatedAt, state.now)
    return when {
        past.toMinutes() < 1 -> stringResource(R.string.map_updated_now)
        past.toHours() < 1 -> stringResource(R.string.map_updated_minutes, past.toMinutes().toInt())
        past.toDays() < 1 -> stringResource(R.string.map_updated_hours, past.toHours().toInt())
        else -> stringResource(R.string.map_updated_days, past.toDays().toInt())
    }
}

private const val LOW_BATTERY = 20

@Composable
private fun PanelButtons(
    state: MapUiState,
    actions: MapActions,
) {
    val spacing = FloveTheme.spacing
    val until = state.myTripUntil
    val paused = state.location.me.paused
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        if (until != null) {
            Text(
                stringResource(R.string.map_trip_running, state.people.partnerName, clockText(until)),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.mintText,
            )
        } else if (state.permission.access == LocationAccess.None && !paused) {
            FloveButton(
                stringResource(R.string.map_allow),
                actions.onAllow,
                Modifier.fillMaxWidth(),
                FloveButtonVariant.Soft,
                leadingIcon = FloveIcons.LocateFixed,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
            if (state.location.active) TripButton(state, actions, Modifier.weight(TRIP_WIDTH))
            FloveButton(
                stringResource(if (paused) R.string.map_resume else R.string.map_pause),
                { actions.onPause(!paused) },
                Modifier.weight(1f),
                if (paused) FloveButtonVariant.Primary else FloveButtonVariant.Soft,
                leadingIcon = if (paused) FloveIcons.Play else FloveIcons.Pause,
                enabled = !state.busy,
            )
        }
    }
}

/** Ends the trip that runs, always; else sets off. Together there is nothing to do, and it wakes up when we part. */
@Composable
private fun TripButton(
    state: MapUiState,
    actions: MapActions,
    modifier: Modifier,
) {
    val going = state.myTripUntil != null
    val (label, icon) =
        when {
            going -> R.string.map_trip_stop to FloveIcons.X
            state.together -> R.string.map_trip_together to FloveIcons.Heart
            else -> R.string.map_on_my_way to FloveIcons.Navigation
        }
    FloveButton(
        stringResource(label),
        { actions.onTrip(!going) },
        modifier,
        if (going) FloveButtonVariant.Danger else FloveButtonVariant.Primary,
        leadingIcon = icon,
        enabled = !state.busy && (going || !state.together),
    )
}

/** The German label is long, so this button gets more of the row. */
private const val TRIP_WIDTH = 1.25f

@Composable
private fun ToConsent(actions: MapActions) {
    FloveButton(
        stringResource(R.string.map_to_consent),
        actions.onOpenLocation,
        Modifier.fillMaxWidth(),
        leadingIcon = FloveIcons.Lock,
    )
}
