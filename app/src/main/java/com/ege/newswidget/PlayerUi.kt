package com.ege.newswidget

import kotlinx.coroutines.flow.map
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/** The small player at the bottom of every screen while something is read aloud; a tap opens the full player. */
@Composable
fun NowPlayingBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val st by Briefing.state.collectAsState()
    val b = st ?: return
    var open by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.clickable { open = true }) {
            Row(Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    var speeds by remember { mutableStateOf(false) }
                    TextButton(
                        onClick = { speeds = true },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                    ) { Text(speedLabel(b.speed)) }
                    androidx.compose.material3.DropdownMenu(expanded = speeds, onDismissRequest = { speeds = false }, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        Voice.SPEEDS.forEach { rate ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(speedLabel(rate)) },
                                onClick = { speeds = false; Briefing.command(context, BriefingService.SPEED, rate) },
                            )
                        }
                    }
                }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(
                        b.label + if (b.total > 1) " · ${b.index + 1}/${b.total}" else "",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1,
                    )
                    Text(b.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalIconButton(onClick = { Briefing.command(context, BriefingService.TOGGLE) }) {
                    Icon(painterResource(if (b.playing) R.drawable.ic_pause else R.drawable.ic_play), stringResource(if (b.playing) R.string.pause else R.string.resume))
                }
                if (b.total > 1) IconButton(onClick = { Briefing.command(context, BriefingService.NEXT) }) {
                    Icon(painterResource(R.drawable.ic_skip_next), stringResource(R.string.next))
                } else if (b.seekable) IconButton(onClick = { Briefing.command(context, BriefingService.SEEK, 15) }) {
                    SkipIcon(forward = true)
                }
                IconButton(onClick = { Briefing.command(context, BriefingService.STOP) }) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.player_close))
                }
            }
            val progress = if (b.durMs > 0) (b.posMs.toFloat() / b.durMs).coerceIn(0f, 1f) else 0f
            if (b.seekable) LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 8.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
        }
    }
    if (open) PlayerSheet { open = false }
}

@Composable
private fun SkipIcon(forward: Boolean, big: Boolean = false) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            painterResource(if (forward) R.drawable.ic_forward else R.drawable.ic_replay),
            stringResource(if (forward) R.string.ahead15 else R.string.back15),
            modifier = Modifier.size(if (big) 34.dp else 26.dp),
        )
        Text("15", fontSize = if (big) 10.sp else 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = if (big) 4.dp else 3.dp))
    }
}

/** The full player: where it is in the story, 15-second jumps, speed and a sleep timer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSheet(onClose: () -> Unit) {
    val context = LocalContext.current
    val st by Briefing.state.collectAsState()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AppSheet(onDismissRequest = onClose, sheetState = sheet) {
        val b = st ?: run { LaunchedEffect(Unit) { onClose() }; return@AppSheet }
        val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) 12.dp else 24.dp).padding(bottom = 24.dp)) {
            Text(
                b.label + if (b.total > 1) " · ${b.index + 1}/${b.total}" else "",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
            Text(b.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(18.dp))

            if (b.seekable) {
                var dragging by remember { mutableStateOf(false) }
                var drag by remember { mutableFloatStateOf(0f) }
                val dur = b.durMs.coerceAtLeast(1)
                Slider(
                    value = if (dragging) drag else (b.posMs.toFloat() / dur).coerceIn(0f, 1f),
                    onValueChange = { dragging = true; drag = it },
                    onValueChangeFinished = {
                        val delta = ((drag * dur - b.posMs) / 1000).toInt()
                        if (delta != 0) Briefing.command(context, BriefingService.SEEK, delta)
                        dragging = false
                    },
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(clock(if (dragging) (drag * dur).toLong() else b.posMs), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.weight(1f))
                    Text(if (b.loading) stringResource(R.string.player_making) else clock(b.durMs), style = MaterialTheme.typography.labelSmall)
                }
            } else {
                // A natural voice was chosen but isn't on the phone yet: say why the phone's voice reads.
                val chosen by remember { context.appStore.data.map { it.appSettings().voice } }.collectAsState(initial = VoiceEngine.PHONE)
                val pack by remember(chosen) { VoicePacks.status(context, chosen) }.collectAsState(initial = VoicePacks.Status.Ready)
                val name = stringResource(chosen.labelRes)
                val note = when {
                    chosen == VoiceEngine.PHONE || pack == VoicePacks.Status.Ready -> stringResource(R.string.player_phone_voice)
                    pack == VoicePacks.Status.WaitingForWifi -> stringResource(R.string.voice_pending_wifi, name)
                    pack is VoicePacks.Status.Downloading -> stringResource(R.string.voice_pending_player, name)
                    else -> stringResource(R.string.voice_missing_player, name)
                }
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { Briefing.command(context, BriefingService.PREV) }) {
                    Icon(painterResource(R.drawable.ic_skip_previous), stringResource(R.string.previous), Modifier.size(30.dp))
                }
                IconButton(onClick = { Briefing.command(context, BriefingService.SEEK, -15) }, modifier = Modifier.size(if (compact) 48.dp else 56.dp)) { SkipIcon(false, big = true) }
                FilledIconButton(onClick = { Briefing.command(context, BriefingService.TOGGLE) }, modifier = Modifier.size(if (compact) 56.dp else 72.dp)) {
                    Icon(painterResource(if (b.playing) R.drawable.ic_pause else R.drawable.ic_play), stringResource(if (b.playing) R.string.pause else R.string.resume), Modifier.size(36.dp))
                }
                IconButton(onClick = { Briefing.command(context, BriefingService.SEEK, 15) }, modifier = Modifier.size(if (compact) 48.dp else 56.dp)) { SkipIcon(true, big = true) }
                IconButton(onClick = { Briefing.command(context, BriefingService.NEXT) }, enabled = b.index + 1 < b.total) {
                    Icon(painterResource(R.drawable.ic_skip_next), stringResource(R.string.next), Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(20.dp))

            Text(stringResource(R.string.player_speed), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Voice.SPEEDS.forEach { v ->
                    FilterChip(selected = b.speed == v, onClick = { Briefing.command(context, BriefingService.SPEED, v) }, label = { Text(speedLabel(v)) })
                }
            }
            Spacer(Modifier.height(12.dp))

            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(b.sleepAt) { while (b.sleepAt > 0) { now = System.currentTimeMillis(); delay(1000) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_timer), null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        b.sleepAt > 0 -> stringResource(R.string.player_sleep_in, clock(b.sleepAt - now))
                        b.sleepEnd -> stringResource(R.string.player_sleep_end_on)
                        else -> stringResource(R.string.player_sleep)
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = b.sleepAt == 0L && !b.sleepEnd, onClick = { Briefing.command(context, BriefingService.SLEEP, 0) }, label = { Text(stringResource(R.string.off)) })
                listOf(15, 30, 60).forEach { m ->
                    FilterChip(selected = false, onClick = { Briefing.command(context, BriefingService.SLEEP, m) }, label = { Text(stringResource(R.string.minutes_short, m)) })
                }
                FilterChip(selected = b.sleepEnd, onClick = { Briefing.command(context, BriefingService.SLEEP, -1) }, label = { Text(stringResource(R.string.player_sleep_end)) })
            }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { Briefing.command(context, BriefingService.STOP); onClose() }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.player_stop))
            }
        }
    }
}
