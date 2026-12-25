package com.hypergrapher.flove.feature.songgames

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hypergrapher.flove.core.ui.songs.packageName
import kotlinx.coroutines.launch

/** The microphone's permission (docs/design/14-music.md 6.4): asked for by the first tap on Record. */
internal data class MicPermission(
    val granted: Boolean,
    /** Android said no; only the settings help when it doesn't ask again. */
    val denied: Boolean,
    /** Records at once when Flove may, else after the yes. */
    val record: () -> Unit,
    val openSettings: () -> Unit,
)

@Composable
internal fun rememberMicPermission(onRecord: () -> Unit): MicPermission {
    val context = LocalContext.current
    val start by rememberUpdatedState(onRecord)
    var granted by remember { mutableStateOf(context.mayRecord()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
            granted = yes
            denied = !yes
            if (yes) start()
        }
    // back from the settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = context.mayRecord()
        if (granted) denied = false
    }
    return MicPermission(
        granted = granted,
        denied = denied,
        record = { if (context.mayRecord()) start() else ask.launch(Manifest.permission.RECORD_AUDIO) },
        openSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        },
    )
}

private fun Context.mayRecord() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
