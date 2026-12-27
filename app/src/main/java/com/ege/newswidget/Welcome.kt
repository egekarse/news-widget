package com.ege.newswidget

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.key
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** First run: pick a home country, topics and alerts, then start reading. */
@Composable
fun WelcomeScreen(s: AppSettings, onComplete: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun edit(change: (AppSettings) -> AppSettings) = scope.launch { context.editApp(change) }
    var step by rememberSaveable { mutableStateOf(0) }
    var requesting by rememberSaveable { mutableStateOf(false) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    fun finish() {
        if (onComplete != null) onComplete() else scope.launch {
            if (!s.onboarded) SharedDesign.skipForNewSetup(context)
            context.editApp { it.completeWelcome(System.currentTimeMillis()) }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        requesting = false
        if (granted && s.onboarded && s.breaking) Breaking.checkNow(context)
        // After repeated denials Android can return immediately without showing a dialog.
        if (!granted && s.askedNotif) blocked = true else finish()
    }
    fun startReading() {
        when {
            !s.wantsAlerts() || notificationsAllowed(context) -> finish()
            Build.VERSION.SDK_INT >= 33 && !Breaking.canNotify(context) -> {
                requesting = true
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> blocked = true
        }
    }
    if (blocked) AppAlertDialog(
        onDismissRequest = { blocked = false; finish() },
        title = { Text(stringResource(R.string.notifications_disabled)) },
        text = { Text(stringResource(R.string.notifications_off)) },
        confirmButton = {
            TextButton(onClick = { blocked = false; openNotificationSettings(context); finish() }) {
                Text(stringResource(R.string.settings))
            }
        },
        dismissButton = {
            TextButton(onClick = { blocked = false; finish() }) { Text(stringResource(R.string.later)) }
        },
    )
    androidx.activity.compose.BackHandler(step > 0) { step-- }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
                key(step) { Column(
                    Modifier.weight(1f).pageEntrance(step).verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Wordmark()
                        Text("${step + 1} / 4", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val titles = listOf(R.string.welcome_title, R.string.pick_sources, R.string.pick_style, R.string.pick_voice)
                    Text(stringResource(titles[step]), style = MaterialTheme.typography.headlineSmall)
                    when (step) {
                    0 -> {
                        Hint(stringResource(R.string.pick_topics_hint))
                        WelcomeTopics(s.topics) { id ->
                            edit { old ->
                                // The last category can go too; Next asks for one (davranis.md, 3).
                                old.copy(topics = if (id in old.topics) old.topics - id else old.topics + id)
                            }
                        }
                    }
                    1 -> {
                        Hint(stringResource(R.string.pick_sources_hint))
                        OutletChoices(s, Feeds.outlets(s.home)) { name -> edit { it.toggleOutlet(name) } }
                        SectorMenu(s, true) { name -> edit { it.toggleOutlet(name) } }
                    }
                    2 -> {
                        PreferenceGroup {
                            DensityPicker(s) { v -> edit { it.copy(density = v) } }
                            LayoutPreview(s)
                            androidx.compose.foundation.layout.Spacer(Modifier.heightIn(min = 10.dp))
                            PreferenceChoice(stringResource(R.string.open_with), OpenMode.entries, s.openMode,
                                { stringResource(it.labelRes) }) { v -> edit { it.copy(openMode = v) } }
                            if (s.openMode == OpenMode.READER) {
                                PreferenceDivider()
                                SwitchRow(stringResource(R.string.reading_default), s.readingDefault) { v ->
                                    edit { it.copy(readingDefault = v) }
                                }
                            }
                        }
                        PreferenceGroup {
                            PreferenceToggle(stringResource(R.string.breaking_alerts), s.breaking, R.drawable.ic_bell) { v ->
                                edit { it.copy(breaking = v) }
                            }
                            PreferenceDivider()
                            PreferenceToggle(stringResource(R.string.digest_title), s.digest && s.digestTimes.isNotEmpty(),
                                R.drawable.ic_feed, stringResource(R.string.daily_description)) { v ->
                                edit { it.copy(digest = v, digestTimes = it.digestTimes.ifEmpty { AppSettings().digestTimes }) }
                            }
                        }
                    }
                    3 -> {
                        Hint(stringResource(R.string.pick_voice_hint))
                        PreferenceGroup {
                            PreferenceChoice(stringResource(R.string.theme), AppThemeMode.entries, s.theme,
                                { stringResource(it.labelRes) }) { v -> edit { it.copy(theme = v) } }
                        }
                        PreferenceGroup {
                            SectionTitle(stringResource(R.string.voice_title))
                            VoiceChoices(s.voice) { voice -> edit { it.copy(voice = voice) } }
                            Hint(stringResource(R.string.voice_download_hint))
                        }
                    }
                    }
                } }
                androidx.compose.material3.HorizontalDivider()
                val noTopic = step == 0 && s.topics.none { it in welcomeIds }
                if (noTopic) Text(stringResource(R.string.pick_one_topic), Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (step > 0) TextButton(onClick = { step-- }) { Text(stringResource(R.string.back)) }
                    Button(enabled = !requesting && !noTopic, onClick = {
                        if (step < 3) step++ else startReading()
                    }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text(stringResource(if (step == 3) R.string.start_reading else R.string.next))
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun FeedGuide(spot: TourSpotlight, menuOpen: Boolean, change: (TourStep?) -> Unit) {
    val step = spot.step
    val index = spot.steps.indexOf(step)
    androidx.activity.compose.BackHandler(!menuOpen) { change(null) }
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp).onGloballyPositioned { spot.guide = it.boundsInRoot() },
        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .42f).dp)
            .verticalScroll(key(step) { rememberScrollState() }).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(step.title), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary)
                Text("${index + 1} / ${spot.steps.size}", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(step.hint), style = MaterialTheme.typography.bodyMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val last = index == spot.steps.lastIndex
                if (!last) TextButton(onClick = { change(null) }) { Text(stringResource(R.string.skip_tour)) }
                if (index > 0) TextButton(onClick = { change(spot.steps[index - 1]) }) { Text(stringResource(R.string.back)) }
                Button(onClick = spot.advance) {
                    Text(stringResource(if (last) R.string.start_reading else R.string.next))
                }
            }
        }
    }
}
