package com.ege.newswidget

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A time of day in minutes after midnight, set by hour and then by five minutes. */
internal object TimePick {
    val hours = (0..23).toList()
    val minutes = (0..55 step 5).toList()
    fun withHour(time: Int, hour: Int) = hour.coerceIn(0, 23) * 60 + time.mod(60)
    fun withMinute(time: Int, minute: Int) = time.coerceIn(0, 1439) / 60 * 60 + minute.coerceIn(0, 59)
    fun two(n: Int) = "%02d".format(n)
}

/**
 * Gözet's own time sheet in the date sheet's look, in place of Android's clock window (Ege, Dec 27):
 * the time in two large boxes, a tap on an hour moves on to the minutes, and Kaydet sets it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeSheet(title: String, start: Int, onDismiss: () -> Unit, onSet: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var time by rememberSaveable { mutableStateOf(start.coerceIn(0, 1439)) }
    var minutes by rememberSaveable { mutableStateOf(false) }
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(title, Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Part(stringResource(R.string.tsheet_hour), TimePick.two(time / 60), !minutes, Modifier.weight(1f)) { minutes = false }
                    Text(":", Modifier.padding(horizontal = 8.dp), fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
                    Part(stringResource(R.string.tsheet_minute), TimePick.two(time % 60), minutes, Modifier.weight(1f)) { minutes = true }
                }
                Spacer(Modifier.height(16.dp))
                if (!minutes) Grid(TimePick.hours, columns = 6, chosen = time / 60, label = { stringResource(R.string.time_hour_n, it) }) { h ->
                    time = TimePick.withHour(time, h); minutes = true
                } else Grid(TimePick.minutes, columns = 4, chosen = time % 60, label = { stringResource(R.string.time_minute_n, it) }) { m ->
                    time = TimePick.withMinute(time, m)
                }
                Spacer(Modifier.height(8.dp))
            }
            Button(onClick = { onSet(time) },
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp).height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.background)) {
                Text(stringResource(R.string.save), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Part(label: String, value: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(if (active) colors.secondaryContainer else colors.surfaceContainer)
        .clickable(role = Role.Button, onClick = onClick).semantics { selected = active }
        .heightIn(min = 76.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val on = if (active) colors.onSecondaryContainer else colors.onSurface
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (active) on else colors.onSurfaceVariant, maxLines = 1)
        Text(value, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = on, maxLines = 1)
    }
}

@Composable
private fun Grid(values: List<Int>, columns: Int, chosen: Int, label: @Composable (Int) -> String, onPick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { v ->
                    val on = v == chosen
                    val said = label(v)
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (on) colors.primary else colors.surfaceContainer)
                        .clickable(role = Role.Button) { onPick(v) }
                        .semantics { contentDescription = said; selected = on }
                        .heightIn(min = 48.dp).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(TimePick.two(v), fontSize = 17.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (on) colors.background else colors.onSurface, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
            }
        }
    }
}
