package com.ege.newswidget

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** A time of day in minutes after midnight, set by hour and by minute. */
internal object TimePick {
    val hours = (0..23).toList()
    val minutes = (0..59).toList()
    fun withHour(time: Int, hour: Int) = hour.coerceIn(0, 23) * 60 + time.mod(60)
    fun withMinute(time: Int, minute: Int) = time.coerceIn(0, 1439) / 60 * 60 + minute.coerceIn(0, 59)
    fun two(n: Int) = "%02d".format(n)
}

private val ROW = 52.dp
private const val SHOWN = 5

/**
 * Gözet's own time sheet: two plain wheels, hour and minute, the chosen row in the middle, and Kaydet under them
 * (Ege, Dec 27: "normal slider yapacaksın sade"). 24-hour, every minute, so a saved 12:03 opens on 12:03.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeSheet(title: String, start: Int, onDismiss: () -> Unit, onSet: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val first = start.coerceIn(0, 1439)
    val hours = rememberLazyListState(first / 60)
    val minutes = rememberLazyListState(first % 60)
    val hour by remember { derivedStateOf { centre(hours, TimePick.hours.size) } }
    val minute by remember { derivedStateOf { centre(minutes, TimePick.minutes.size) } }
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(title, Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(ROW * SHOWN), contentAlignment = Alignment.Center) {
                // A quiet band behind the chosen row of both wheels.
                Box(Modifier.fillMaxWidth().height(ROW).background(colors.surfaceContainer, RoundedCornerShape(14.dp)))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Wheel(hours, TimePick.hours, hour, stringResource(R.string.tsheet_hour)) { stringResource(R.string.time_hour_n, it) }
                    Text(":", Modifier.padding(horizontal = 6.dp), fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                    Wheel(minutes, TimePick.minutes, minute, stringResource(R.string.tsheet_minute)) { stringResource(R.string.time_minute_n, it) }
                }
            }
            Button(onClick = { onSet(hour * 60 + minute) },
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp).height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.background)) {
                Text(stringResource(R.string.save), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** The row in the middle: the first one shown, or the next once more than half of the first has scrolled away. */
private fun centre(state: LazyListState, count: Int): Int {
    val size = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return state.firstVisibleItemIndex
    val i = state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset * 2 > size) 1 else 0
    return i.coerceIn(0, count - 1)
}

// The wheel keeps its own drags and flings, so pulling it never pulls the sheet closed.
private val keepScroll = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
}

@Composable
private fun Wheel(state: LazyListState, values: List<Int>, chosen: Int, name: String, said: @Composable (Int) -> String) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val now = said(values[chosen])
    LazyColumn(state = state, flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = PaddingValues(vertical = ROW * (SHOWN / 2)),
        modifier = Modifier.width(96.dp).height(ROW * SHOWN).nestedScroll(keepScroll)
            // TalkBack reads it as one slider: swipe up or down, or the volume keys, to change it.
            .clearAndSetSemantics {
                contentDescription = name; stateDescription = now
                progressBarRangeInfo = ProgressBarRangeInfo(chosen.toFloat(), 0f..(values.size - 1).toFloat(), values.size - 2)
                setProgress { v -> scope.launch { state.animateScrollToItem(v.toInt().coerceIn(0, values.size - 1)) }; true }
            }) {
        items(values.size) { i ->
            val on = i == chosen
            val far = kotlin.math.abs(i - chosen)
            Box(Modifier.fillMaxWidth().height(ROW), contentAlignment = Alignment.Center) {
                Text(TimePick.two(values[i]), fontSize = if (on) 26.sp else 21.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) colors.onSurface else colors.onSurfaceVariant.copy(alpha = if (far == 1) 0.75f else 0.4f), maxLines = 1)
            }
        }
    }
}
