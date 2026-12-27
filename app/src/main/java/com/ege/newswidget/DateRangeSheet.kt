package com.ege.newswidget

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/**
 * Choosing a range in the date sheet (davranis.md, 14). [editingEnd] is which box is active. The first tap sets the
 * start, the next the end; an end before the start swaps them; a single day is a range of one day.
 */
internal object DateRange {
    data class Pick(val start: LocalDate?, val end: LocalDate?, val editingEnd: Boolean)

    fun tap(p: Pick, day: LocalDate): Pick = when {
        p.start == null -> Pick(day, null, true)
        !p.editingEnd -> Pick(day, p.end?.takeIf { !it.isBefore(day) }, true)
        day.isBefore(p.start) -> Pick(day, p.start, false)
        else -> Pick(p.start, day, false)
    }

    /** UTC midnight, as the search uses. */
    fun millis(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun date(ms: Long): LocalDate = java.time.Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()

    /** The 42 days shown for a month, Monday first; days outside the month are null. */
    fun grid(month: YearMonth): List<LocalDate?> {
        val lead = month.atDay(1).dayOfWeek.value - 1
        return List(42) { i -> (i - lead + 1).takeIf { it in 1..month.lengthOfMonth() }?.let { month.atDay(it) } }
    }

    /** "12 Ara 2026", or "12 – 20 Ara 2026" for a range, for the chip. */
    fun label(from: LocalDate, to: LocalDate, locale: Locale): String {
        val full = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
        return when {
            from == to -> full.format(from)
            from.year == to.year && from.month == to.month -> "${from.dayOfMonth} – ${full.format(to)}"
            from.year == to.year -> DateTimeFormatter.ofPattern("d MMM", locale).format(from) + " – " + full.format(to)
            else -> full.format(from) + " – " + full.format(to)
        }
    }

    /** The earliest year in the quick choice. */
    const val FIRST_YEAR = 2005
}
