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

/** Gözet's own date range sheet, in the Gelişmiş arama look (replaces Material's picker, Ege, Dec 27). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateRangeSheet(from: Long?, to: Long?, onDismiss: () -> Unit, onApply: (Long?, Long?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val today = remember { LocalDate.now() }
    val had = from != null
    var start by rememberSaveable { mutableStateOf(from?.let { DateRange.date(it).toEpochDay() }) }
    var end by rememberSaveable { mutableStateOf(to?.let { DateRange.date(it).toEpochDay() }?.takeIf { it != start }) }
    var editingEnd by rememberSaveable { mutableStateOf(false) }
    var shownMonth by rememberSaveable { mutableStateOf((from?.let { YearMonth.from(DateRange.date(it)) } ?: YearMonth.from(today)).let { it.year * 12 + it.monthValue - 1 }) }
    var quick by rememberSaveable { mutableStateOf(false) }
    val s = start?.let(LocalDate::ofEpochDay)
    val e = end?.let(LocalDate::ofEpochDay)
    val month = YearMonth.of(shownMonth / 12, shownMonth % 12 + 1)
    val thisMonth = YearMonth.from(today)
    val shortDate = remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale) }
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.adv_range_title), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold))
                val any = s != null
                TextButton(enabled = any, onClick = { start = null; end = null; editingEnd = false }) {
                    Text(stringResource(R.string.adv_clear), fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        color = if (any) colors.secondary else colors.outline.copy(alpha = 0.7f))
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EndBox(stringResource(R.string.adv_from), s?.let(shortDate::format), !editingEnd || s == null, Modifier.weight(1f)) {
                        editingEnd = false; s?.let { shownMonth = it.year * 12 + it.monthValue - 1 }; quick = false
                    }
                    EndBox(stringResource(R.string.adv_to), e?.let(shortDate::format), editingEnd && s != null, Modifier.weight(1f)) {
                        if (s != null) { editingEnd = true; (e ?: s).let { shownMonth = it.year * 12 + it.monthValue - 1 } }
                    }
                }
                Spacer(Modifier.height(14.dp))
                MonthHeader(month, locale, back = month.year > DateRange.FIRST_YEAR || month.monthValue > 1, forward = month.isBefore(thisMonth),
                    open = quick, onBack = { shownMonth -= 1 }, onForward = { shownMonth += 1 }, onToggle = { quick = !quick })
                if (quick) QuickMonths(month, thisMonth, locale) { picked -> shownMonth = picked.year * 12 + picked.monthValue - 1; quick = false }
                else MonthGrid(month, today, s, e, locale) { day ->
                    val p = DateRange.tap(DateRange.Pick(s, e, editingEnd && s != null), day)
                    start = p.start?.toEpochDay(); end = p.end?.takeIf { it != p.start }?.toEpochDay(); editingEnd = p.editingEnd
                }
                Spacer(Modifier.height(8.dp))
            }
            val can = s != null || had
            Button(onClick = { onApply(s?.let(DateRange::millis), (e ?: s)?.let(DateRange::millis)) }, enabled = can,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp).height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.background,
                    disabledContainerColor = colors.surfaceContainerHighest, disabledContentColor = colors.onSurfaceVariant)) {
                Text(stringResource(R.string.adv_apply), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun EndBox(label: String, value: String?, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pick = stringResource(R.string.adv_pick)
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(if (active) colors.secondaryContainer else colors.surfaceContainer)
        .clickable(role = Role.Button, onClick = onClick).semantics { selected = active }
        .heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.Center) {
        val on = if (active) colors.onSecondaryContainer else colors.onSurface
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (active) on else colors.onSurfaceVariant, maxLines = 1)
        Text(value ?: pick, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (value == null) colors.onSurfaceVariant else on,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MonthHeader(month: YearMonth, locale: Locale, back: Boolean, forward: Boolean, open: Boolean,
                        onBack: () -> Unit, onForward: () -> Unit, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val name = month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) } + " " + month.year
    val chooser = stringResource(R.string.adv_choose_month)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = chooser, role = Role.Button, onClick = onToggle)
            .heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
            Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.padding(start = 4.dp).size(18.dp).rotate(if (open) 270f else 90f),
                tint = colors.onSurfaceVariant)
        }
        if (!open) {
            Arrow(stringResource(R.string.adv_prev_month), back, 180f, onBack)
            Arrow(stringResource(R.string.adv_next_month), forward, 0f, onForward)
        }
    }
}

@Composable
private fun Arrow(label: String, enabled: Boolean, turn: Float, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(20.dp).rotate(turn),
            tint = if (enabled) colors.onSurface else colors.outline.copy(alpha = 0.4f))
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, start: LocalDate?, end: LocalDate?, locale: Locale, onDay: (LocalDate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val full = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val todayWord = stringResource(R.string.adv_day_today)
    val startWord = stringResource(R.string.adv_from)
    val endWord = stringResource(R.string.adv_to)
    val inWord = stringResource(R.string.adv_day_in_range)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        DayOfWeek.entries.forEach { d ->
            Text(d.getDisplayName(TextStyle.SHORT_STANDALONE, locale), Modifier.weight(1f), textAlign = TextAlign.Center,
                fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant, maxLines = 1)
        }
    }
    Spacer(Modifier.height(4.dp))
    val last = end ?: start
    DateRange.grid(month).chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth()) {
            week.forEach { day ->
                Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                    if (day != null) {
                        val future = day.isAfter(today)
                        val isStart = day == start
                        val isEnd = day == last
                        val inside = start != null && last != null && day.isAfter(start) && day.isBefore(last)
                        val band = colors.secondaryContainer.copy(alpha = 0.6f)
                        // The soft band runs between the ends; at an end it covers only the inner half.
                        if (start != null && last != null && start != last && (inside || isStart || isEnd)) {
                            Row(Modifier.fillMaxWidth().height(40.dp)) {
                                Box(Modifier.weight(1f).height(40.dp).background(if (inside || isEnd) band else Color.Transparent))
                                Box(Modifier.weight(1f).height(40.dp).background(if (inside || isStart) band else Color.Transparent))
                            }
                        }
                        val edge = isStart || isEnd
                        val desc = buildList {
                            add(full.format(day))
                            if (day == today) add(todayWord)
                            if (isStart) add(startWord)
                            if (isEnd && !isStart) add(endWord)
                            if (inside) add(inWord)
                        }.joinToString(", ")
                        Box(Modifier.size(44.dp).clip(CircleShape)
                            .background(if (edge) colors.secondary else Color.Transparent)
                            .then(if (day == today && !edge) Modifier.border(1.2.dp, colors.secondary, CircleShape) else Modifier)
                            .clickable(enabled = !future, role = Role.Button) { onDay(day) }
                            .semantics { contentDescription = desc; selected = edge },
                            contentAlignment = Alignment.Center) {
                            Text(day.dayOfMonth.toString(), fontSize = 15.sp,
                                fontWeight = if (edge || day == today) FontWeight.SemiBold else FontWeight.Normal,
                                color = when {
                                    edge -> colors.onSecondary
                                    future -> colors.outline.copy(alpha = 0.45f)
                                    else -> colors.onSurface
                                }, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** The quick month and year choice: a year line with arrows and the twelve months; later months are off. */
@Composable
private fun QuickMonths(month: YearMonth, thisMonth: YearMonth, locale: Locale, onPick: (YearMonth) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var year by rememberSaveable { mutableStateOf(month.year) }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Arrow(stringResource(R.string.adv_prev_year), year > DateRange.FIRST_YEAR, 180f) { year -= 1 }
        Text(year.toString(), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
        Arrow(stringResource(R.string.adv_next_year), year < thisMonth.year, 0f) { year += 1 }
    }
    Spacer(Modifier.height(6.dp))
    (1..12).chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { m ->
                val ym = YearMonth.of(year, m)
                val later = ym.isAfter(thisMonth)
                val on = ym == month
                val name = java.time.Month.of(m).getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                    .background(if (on) colors.secondaryContainer else colors.surfaceContainer)
                    .clickable(enabled = !later, role = Role.Button) { onPick(ym) }
                    .semantics { contentDescription = "$name $year"; selected = on }
                    .padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = when { on -> colors.onSecondaryContainer; later -> colors.outline.copy(alpha = 0.45f); else -> colors.onSurface })
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}
