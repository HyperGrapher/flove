package com.hypergrapher.flove.feature.location

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.location.LocationAccess
import com.hypergrapher.flove.core.location.LocationPermission
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.notifications.NotificationPermissions

/** Asks for the position and remembers when the system no longer shows its dialog. */
class PermissionAsk internal constructor(
    /** Denied for good: only the settings help (docs/design/06-location.md §5.5). */
    val blocked: Boolean,
    /** Shows the system's dialog, or opens the settings when it would not appear. */
    val position: () -> Unit,
    /** "Allow all the time" was refused for good: [always] opens the settings (review M20 L6). */
    val alwaysBlocked: Boolean,
    /** "Allow all the time", for places and for always sharing. */
    val always: () -> Unit,
)

@Composable
internal fun rememberPermissionAsk(
    permission: LocationPermission,
    /** After the dialog; true when Flove may see the position now, even roughly. */
    onPosition: (Boolean) -> Unit,
    onAlways: () -> Unit,
): PermissionAsk {
    val activity = LocalActivity.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    var alwaysBlocked by rememberSaveable { mutableStateOf(false) }
    val answered by rememberUpdatedState(onPosition)
    val answeredAlways by rememberUpdatedState(onAlways)
    val settings =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { answeredAlways() }
    val background =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            alwaysBlocked = !granted && !activity.explains(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            answeredAlways()
        }
    // which of the two questions the dialog belongs to
    var forPlaces by rememberSaveable { mutableStateOf(false) }

    fun askAlways() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || permission.always) {
            answeredAlways()
        } else {
            background.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }
    val dialog =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val granted = result.values.any { it }
            blocked = !granted && !activity.explains()
            when {
                !forPlaces -> {
                    answered(granted)
                }

                result[Manifest.permission.ACCESS_FINE_LOCATION] == true -> {
                    askAlways()
                }

                else -> {
                    alwaysBlocked = !activity.explains(Manifest.permission.ACCESS_FINE_LOCATION)
                    answeredAlways()
                }
            }
        }
    return remember(permission, blocked, alwaysBlocked, activity) {
        PermissionAsk(
            blocked = blocked && permission.access == LocationAccess.None,
            position = {
                forPlaces = false
                if (blocked && activity != null) settings.launch(appSettings(activity)) else dialog.launch(BOTH)
            },
            alwaysBlocked = alwaysBlocked && !permission.placesWork,
            always = {
                forPlaces = true
                when {
                    alwaysBlocked && !permission.placesWork && activity != null -> {
                        settings.launch(
                            appSettings(activity),
                        )
                    }

                    permission.access == LocationAccess.Precise -> {
                        askAlways()
                    }

                    else -> {
                        dialog.launch(BOTH)
                    }
                }
            },
        )
    }
}

private val BOTH = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun Activity?.explains(permission: String = Manifest.permission.ACCESS_COARSE_LOCATION): Boolean =
    this?.shouldShowRequestPermissionRationale(permission) == true

/** Whether my own notifications can be seen; sharing in the background shows one. */
class NotificationAsk internal constructor(
    val off: Boolean,
    /** Asks when Android still wants to be asked, and goes on whatever the answer is. */
    val first: () -> Unit,
    /** Turns them on: the system's dialog, or the settings when it would not appear. */
    val turnOn: () -> Unit,
)

@Composable
internal fun rememberNotificationAsk(goOn: () -> Unit): NotificationAsk {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var off by remember { mutableStateOf(!NotificationPermissions.allowed(context)) }
    val next by rememberUpdatedState(goOn)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { off = !NotificationPermissions.allowed(context) }
    val before =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { next() }
    val later =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            off = !granted
            if (!granted && !activity.explains(NotificationPermissions.RUNTIME_PERMISSION)) {
                context.startActivity(NotificationPermissions.settingsIntent(context))
            }
        }
    val asks = off && NotificationPermissions.needsRuntimeRequest
    return NotificationAsk(
        off,
        first = { if (asks) before.launch(NotificationPermissions.RUNTIME_PERMISSION) else next() },
        turnOn = {
            if (asks) {
                later.launch(NotificationPermissions.RUNTIME_PERMISSION)
            } else {
                context.startActivity(NotificationPermissions.settingsIntent(context))
            }
        },
    )
}

private fun appSettings(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

/** Why places need "Allow all the time", before the system asks (docs/design/06-location.md §4). */
@Composable
internal fun PlacesPermissionContent(
    partner: String,
    onContinue: () -> Unit,
    onLater: () -> Unit,
) {
    Explainer(
        stringResource(R.string.places_permission_title),
        stringResource(R.string.places_permission_body, partner),
        listOf(
            Point(
                FloveIcons.MapPin,
                FloveTheme.colors.sky,
                stringResource(R.string.places_permission_when, partner),
                stringResource(R.string.places_permission_when_hint),
            ),
            Point(
                FloveIcons.EyeOff,
                FloveTheme.colors.mint,
                stringResource(R.string.places_permission_never),
                stringResource(R.string.places_permission_never_hint, partner),
            ),
        ),
        stringResource(R.string.places_permission_continue) to onContinue,
        stringResource(R.string.places_permission_later) to onLater,
    )
}

/** What "Always share location" means, before it is switched on and the system asks (§3, §5). */
@Composable
internal fun AlwaysContent(
    partner: String,
    /** The system still has to be asked for "Allow all the time". */
    asks: Boolean,
    onContinue: () -> Unit,
    onLater: () -> Unit,
) {
    val c = FloveTheme.colors
    Explainer(
        stringResource(R.string.always_title),
        stringResource(R.string.always_body, partner),
        listOf(
            Point(
                FloveIcons.Bell,
                c.sky,
                stringResource(R.string.always_visible),
                stringResource(R.string.always_visible_hint),
            ),
            Point(
                FloveIcons.BatteryLow,
                c.amber,
                stringResource(R.string.always_battery),
                stringResource(R.string.always_battery_hint),
            ),
        ),
        stringResource(if (asks) R.string.places_permission_continue else R.string.always_confirm) to onContinue,
        stringResource(R.string.location_not_now) to onLater,
        note = if (asks) stringResource(R.string.always_permission) else null,
    )
}

/** What "On my way" does, before it starts (§3): until when, what my partner hears, and what comes after. */
@Composable
internal fun TripContent(
    partner: String,
    /** False when nobody knows where my partner is today, so the trip can't notice that we are together. */
    partnerKnown: Boolean,
    after: ShareMode?,
    onStart: () -> Unit,
    onLater: () -> Unit,
) {
    val c = FloveTheme.colors
    Explainer(
        stringResource(R.string.trip_title, partner),
        stringResource(R.string.trip_body, partner),
        listOf(
            Point(
                FloveIcons.Heart,
                c.rose,
                stringResource(R.string.trip_until),
                if (partnerKnown) {
                    stringResource(R.string.trip_until_hint)
                } else {
                    stringResource(R.string.trip_until_unknown, partner)
                },
            ),
            Point(
                FloveIcons.BellRing,
                c.sky,
                stringResource(R.string.trip_told, partner),
                stringResource(R.string.trip_told_hint),
            ),
            Point(
                FloveIcons.Repeat,
                c.mint,
                stringResource(R.string.trip_after),
                if (after == null) {
                    stringResource(R.string.trip_after_nothing)
                } else {
                    stringResource(R.string.trip_after_mode, stringResource(after.label()))
                },
            ),
        ),
        stringResource(R.string.trip_start) to onStart,
        stringResource(R.string.location_not_now) to onLater,
    )
}

private class Point(
    val icon: ImageVector,
    val tint: Color,
    val title: String,
    val hint: String,
)

/** A sheet that explains before it does something: a picture, one sentence, a few facts, yes and not now. */
@Composable
private fun Explainer(
    title: String,
    body: String,
    points: List<Point>,
    yes: Pair<String, () -> Unit>,
    no: Pair<String, () -> Unit>,
    note: String? = null,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    // with a large font the facts scroll, and the buttons stay in sight (review M20 L1)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            val short = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP
            SceneArt(Scene.Pins, size = if (short) FloveTheme.sizes.sceneCard else FloveTheme.sizes.art)
            Text(title, style = FloveTheme.type.title, color = c.text, textAlign = TextAlign.Center)
            Text(body, style = FloveTheme.type.body, color = c.text2, textAlign = TextAlign.Center)
            ListGroup(Modifier.padding(top = spacing.s2)) {
                points.forEach {
                    ListRow(it.title, icon = it.icon, tint = it.tint, subtitle = it.hint, divider = it != points.last())
                }
            }
            if (note != null) {
                Text(note, style = FloveTheme.type.small, color = c.text2, textAlign = TextAlign.Center)
            }
        }
        FloveButton(yes.first, yes.second, Modifier.fillMaxWidth().padding(top = spacing.s5))
        FloveButton(no.first, no.second, Modifier.fillMaxWidth().padding(top = spacing.s3), FloveButtonVariant.Ghost)
    }
}

internal const val SHORT_SCREEN_DP = 700
