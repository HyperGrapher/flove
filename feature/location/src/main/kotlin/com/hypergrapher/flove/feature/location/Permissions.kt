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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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

/** Asks for the position and remembers when the system no longer shows its dialog. */
class PermissionAsk internal constructor(
    /** Denied for good: only the settings help (docs/design/06-location.md §5.5). */
    val blocked: Boolean,
    /** Shows the system's dialog, or opens the settings when it would not appear. */
    val position: () -> Unit,
    /** "Allow all the time", for places. */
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
    val answered by rememberUpdatedState(onPosition)
    val answeredAlways by rememberUpdatedState(onAlways)
    val settings =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { answeredAlways() }
    val background =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { answeredAlways() }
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
                !forPlaces -> answered(granted)
                result[Manifest.permission.ACCESS_FINE_LOCATION] == true -> askAlways()
                else -> answeredAlways()
            }
        }
    return remember(permission, blocked, activity) {
        PermissionAsk(
            blocked = blocked && permission.access == LocationAccess.None,
            position = {
                forPlaces = false
                if (blocked && activity != null) settings.launch(appSettings(activity)) else dialog.launch(BOTH)
            },
            always = {
                forPlaces = true
                if (permission.access == LocationAccess.Precise) askAlways() else dialog.launch(BOTH)
            },
        )
    }
}

private val BOTH = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun Activity?.explains(): Boolean =
    this?.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION) == true

private fun appSettings(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

/** Why places need "Allow all the time", before the system asks (docs/design/06-location.md §4). */
@Composable
internal fun ColumnScope.PlacesPermissionContent(
    partner: String,
    onContinue: () -> Unit,
    onLater: () -> Unit,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        SceneArt(Scene.Pins, size = FloveTheme.sizes.art)
        Text(
            stringResource(R.string.places_permission_title),
            style = FloveTheme.type.title,
            color = c.text,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.places_permission_body, partner),
            style = FloveTheme.type.body,
            color = c.text2,
            textAlign = TextAlign.Center,
        )
        ListGroup(Modifier.padding(top = spacing.s2)) {
            ListRow(
                stringResource(R.string.places_permission_when),
                icon = FloveIcons.MapPin,
                tint = c.sky,
                subtitle = stringResource(R.string.places_permission_when_hint),
            )
            ListRow(
                stringResource(R.string.places_permission_never),
                icon = FloveIcons.EyeOff,
                tint = c.mint,
                subtitle = stringResource(R.string.places_permission_never_hint, partner),
                divider = false,
            )
        }
        FloveButton(
            stringResource(R.string.places_permission_continue),
            onContinue,
            Modifier.fillMaxWidth().padding(top = spacing.s2),
        )
        FloveButton(
            stringResource(R.string.places_permission_later),
            onLater,
            Modifier.fillMaxWidth(),
            FloveButtonVariant.Ghost,
        )
    }
}
