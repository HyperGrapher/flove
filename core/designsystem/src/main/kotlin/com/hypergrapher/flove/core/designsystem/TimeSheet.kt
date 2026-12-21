package com.hypergrapher.flove.core.designsystem

import android.text.format.DateFormat
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/**
 * A bottom sheet with a clock, for a time of day as minutes after midnight (a notification time, a letter's opening
 * time). [onConfirm] gets the picked minutes; the 12- or 24-hour face follows the phone's setting.
 */
@Composable
fun FloveTimeSheet(
    initialMinutes: Int,
    confirmText: String,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val state =
        rememberTimePickerState(
            initialHour = initialMinutes / MINUTES_PER_HOUR,
            initialMinute = initialMinutes % MINUTES_PER_HOUR,
            is24Hour = DateFormat.is24HourFormat(context),
        )
    FloveBottomSheet(onDismiss = onDismiss) {
        TimePicker(state = state, modifier = Modifier.align(Alignment.CenterHorizontally))
        FloveButton(
            text = confirmText,
            onClick = { onConfirm(state.hour * MINUTES_PER_HOUR + state.minute) },
            modifier = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4),
        )
    }
}

private const val MINUTES_PER_HOUR = 60
