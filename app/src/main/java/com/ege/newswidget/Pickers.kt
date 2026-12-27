package com.ege.newswidget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.TimePickerDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    /** "15 Aralık 2010": the day with its month written out. */
    fun longLabel(utc: Long, locale: java.util.Locale): String =
        java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", locale).format(day(utc))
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
    val c = MaterialTheme.colorScheme
    // Google's calendar on the sheets' page colour, with Kil for the chosen day and year and today's ring.
    val dc = DatePickerDefaults.colors(containerColor = c.background, titleContentColor = c.onSurface, headlineContentColor = c.onSurfaceVariant,
        weekdayContentColor = c.onSurfaceVariant, subheadContentColor = c.onSurfaceVariant, navigationContentColor = c.onSurface,
        yearContentColor = c.onSurface, currentYearContentColor = c.secondary, selectedYearContentColor = c.onSecondary,
        selectedYearContainerColor = c.secondary, dayContentColor = c.onSurface, disabledDayContentColor = c.outline.copy(alpha = 0.45f),
        selectedDayContentColor = c.onSecondary, selectedDayContainerColor = c.secondary, todayContentColor = c.secondary,
        todayDateBorderColor = c.secondary, dividerColor = c.outlineVariant)
    val chosen = state.selectedDateMillis
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    DatePickerDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(28.dp), colors = dc,
        confirmButton = { SaveButton(enabled = chosen != null) { chosen?.let(onPick) } },
        dismissButton = { QuietButton(onDismiss) }) {
        DatePicker(state, colors = dc, showModeToggle = false,
            title = { Text(title, Modifier.padding(start = 24.dp, end = 12.dp, top = 20.dp), style = sheetTitle) },
            headline = {
                // The chosen day in bold with its month written out (Ege, Dec 27: "15 Aralık 2010").
                Text(chosen?.let { PickerDays.longLabel(it, locale) } ?: "", Modifier.padding(start = 24.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onSurface, maxLines = 1)
            })
    }
}

/** Gözet's sheet title: 20 sp, semibold. */
private val sheetTitle: androidx.compose.ui.text.TextStyle @Composable get() = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold)

/** Kaydet as the sheets' filled pill. */
@Composable
private fun SaveButton(enabled: Boolean = true, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Button(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.background,
            disabledContainerColor = c.surfaceContainerHighest, disabledContentColor = c.onSurfaceVariant)) {
        Text(stringResource(R.string.save), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Vazgeç, quiet beside it. */
@Composable
private fun QuietButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(stringResource(R.string.cancel), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Material's own clock dial, 24-hour, in a dialog laid out as Google's own time dialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoogleTime(title: String, start: Int, onDismiss: () -> Unit, onSet: (Int) -> Unit) {
    val first = start.coerceIn(0, 1439)
    val state = rememberTimePickerState(initialHour = first / 60, initialMinute = first % 60, is24Hour = true)
    val c = MaterialTheme.colorScheme
    // Google's dial with the same Kil hand and chosen hour as the calendar's chosen day.
    val tc = TimePickerDefaults.colors(clockDialColor = c.surfaceContainer, clockDialSelectedContentColor = c.onSecondary,
        clockDialUnselectedContentColor = c.onSurface, selectorColor = c.secondary, containerColor = c.background,
        timeSelectorSelectedContainerColor = c.secondary, timeSelectorUnselectedContainerColor = c.surfaceContainer,
        timeSelectorSelectedContentColor = c.onSecondary, timeSelectorUnselectedContentColor = c.onSurface)
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = c.background) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, Modifier.fillMaxWidth().padding(bottom = 20.dp), style = sheetTitle, color = c.onSurface)
                TimePicker(state, colors = tc)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    QuietButton(onDismiss)
                    Spacer(Modifier.width(8.dp))
                    SaveButton { onSet(state.hour * 60 + state.minute) }
                }
            }
        }
    }
}
