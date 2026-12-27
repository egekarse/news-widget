package com.ege.newswidget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneOffset

/** The days and years Google's own calendar may offer: 2005 to today, and an end never before its start. */
internal object PickerDays {
    const val FIRST_YEAR = 2005
    private fun day(utc: Long) = LocalDate.ofEpochDay(Math.floorDiv(utc, 86_400_000L))
    fun allowed(utc: Long, today: LocalDate, notBefore: Long?, notAfter: Long?): Boolean {
        val d = day(utc)
        return d.year >= FIRST_YEAR && !d.isAfter(today) &&
            (notBefore == null || !d.isBefore(day(notBefore))) && (notAfter == null || !d.isAfter(day(notAfter)))
    }
    fun years(today: LocalDate) = FIRST_YEAR..today.year
    fun todayUtc(): LocalDate = LocalDate.now()
    /** The picker's own value is the day at midnight UTC; the search keeps the same. */
    fun utc(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}

/**
 * Material's own date picker (Google's calendar, with its year list behind the month's name), only in Gözet's
 * colours, font and corners from the theme (Ege, Dec 27: "direkt Apple veya Google'ın ... seçimlerinden al").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoogleDate(title: String, value: Long?, notBefore: Long?, notAfter: Long?, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val today = PickerDays.todayUtc()
    val state = rememberDatePickerState(initialSelectedDateMillis = value, yearRange = PickerDays.years(today),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = PickerDays.allowed(utcTimeMillis, today, notBefore, notAfter)
            override fun isSelectableYear(year: Int) = year in PickerDays.years(today)
        })
    DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = { TextButton(enabled = state.selectedDateMillis != null, onClick = { state.selectedDateMillis?.let(onPick) }) {
            Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }) {
        DatePicker(state, title = { Text(title, Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) })
    }
}

/** Material's own clock dial, 24-hour, in a dialog laid out as Google's own time dialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoogleTime(title: String, start: Int, onDismiss: () -> Unit, onSet: (Int) -> Unit) {
    val first = start.coerceIn(0, 1439)
    val state = rememberTimePickerState(initialHour = first / 60, initialMinute = first % 60, is24Hour = true)
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, Modifier.fillMaxWidth().padding(bottom = 20.dp), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TimePicker(state)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = { onSet(state.hour * 60 + state.minute) }) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
}
