package com.hypergrapher.flove.core.designsystem

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Midnight UTC of this day, the form Material's date picker works in. */
private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toPickedDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * A date picker in a Flove dialog (surface colour, rose OK). [maxDate] makes later days unselectable: a day that has
 * not happened yet cannot be a start date or a memory.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloveDatePickerDialog(
    initial: LocalDate,
    onPicked: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    maxDate: LocalDate? = null,
    minDate: LocalDate? = null,
) {
    val colors = FloveTheme.colors
    val selectable =
        remember(maxDate, minDate) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    (maxDate == null || utcTimeMillis <= maxDate.toPickerMillis()) &&
                        (minDate == null || utcTimeMillis >= minDate.toPickerMillis())

                override fun isSelectableYear(year: Int) =
                    (maxDate == null || year <= maxDate.year) && (minDate == null || year >= minDate.year)
            }
        }
    val pickerState =
        rememberDatePickerState(
            initialSelectedDateMillis = initial.toPickerMillis(),
            selectableDates = selectable,
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { pickerState.selectedDateMillis?.let { onPicked(it.toPickedDate()) } },
                enabled = pickerState.selectedDateMillis != null,
            ) { Text(stringResource(R.string.action_ok), color = colors.rose) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = colors.text2)
            }
        },
        colors = DatePickerDefaults.colors(containerColor = colors.surface),
    ) {
        DatePicker(state = pickerState, colors = DatePickerDefaults.colors(containerColor = colors.surface))
    }
}
