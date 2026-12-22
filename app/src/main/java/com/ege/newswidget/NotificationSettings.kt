package com.ege.newswidget

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal fun AppSettings.wantsAlerts() = breaking || (digest && digestTimes.isNotEmpty())

internal fun notificationsAllowed(context: Context) =
    Breaking.canNotify(context) && NotificationManagerCompat.from(context).areNotificationsEnabled()

internal fun channelAllowed(context: Context, id: String): Boolean =
    notificationsAllowed(context) && context.getSystemService(android.app.NotificationManager::class.java)
        .getNotificationChannel(id)?.importance != android.app.NotificationManager.IMPORTANCE_NONE

internal fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }.onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
}

@Composable
internal fun NotificationSettings(s: AppSettings, edit: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val daily = s.digest && s.digestTimes.isNotEmpty()
    fun allowed() = (!s.breaking || channelAllowed(context, "breaking")) && (!daily || channelAllowed(context, "digest"))
    var enabled by remember(s.breaking, daily) { mutableStateOf(allowed()) }
    DisposableEffect(lifecycle, s.breaking, daily) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = allowed()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // A legacy empty schedule was effectively disabled. Never turn it on without a user action.
    if (!enabled && (s.breaking || daily)) {
        PreferenceGroup {
            PreferenceLink(stringResource(R.string.notifications_disabled), stringResource(R.string.settings)) {
                openNotificationSettings(context)
            }
        }
    }
    PreferenceGroup {
        PreferenceToggle(stringResource(R.string.breaking_alerts), s.breaking, R.drawable.ic_bell) { v ->
            edit { it.copy(breaking = v) }
        }
        AnimatedVisibility(s.breaking) {
            Column {
                PreferenceDivider()
                PreferenceEditor(stringResource(R.string.breaking_countries),
                    selectionSummary(s.breakingRegions.map { regionName(it) })) {
                    RegionPicker(s.breakingRegions) { regions -> edit { it.copy(breakingRegions = regions) } }
                }
                PreferenceDivider()
                PreferenceEditor(stringResource(R.string.alert_sensitivity),
                    stringResource(R.string.frequency_summary, stringResource(s.sensitivity.labelRes), s.alertsPerHour)) {
                    ChoiceChips(Sensitivity.entries, s.sensitivity, { stringResource(it.labelRes) },
                        { v -> edit { it.copy(sensitivity = v) } })
                    SectionTitle(stringResource(R.string.alerts_per_hour))
                    ChoiceChips(listOf(1, 2, 3, 5, 10), s.alertsPerHour, { "$it" },
                        { v -> edit { it.copy(alertsPerHour = v) } })
                    SwitchRow(stringResource(R.string.single_breaking), s.singleBreaking) { v ->
                        edit { it.copy(singleBreaking = v) }
                    }
                }
                PreferenceDivider()
                PreferenceEditor(stringResource(R.string.alert_words), selectionSummary(s.alertWords)) {
                    WordEditor(s.alertWords,
                        onRemove = { w -> edit { it.copy(alertWords = it.alertWords - w) } },
                        onAdd = { w -> edit { it.copy(alertWords = (it.alertWords + w).distinct()) } })
                }
                PreferenceDivider()
                PreferenceToggle(stringResource(R.string.quiet_label), s.quietNights,
                    detail = stringResource(R.string.quiet_hours)) { v -> edit { it.copy(quietNights = v) } }
            }
        }
    }
    PreferenceGroup {
        PreferenceToggle(stringResource(R.string.digest_title), daily, R.drawable.ic_feed,
            stringResource(R.string.daily_description)) { v ->
            edit { it.copy(digest = v, digestTimes = it.digestTimes.ifEmpty { AppSettings().digestTimes }) }
        }
        AnimatedVisibility(daily) {
            Column {
                PreferenceDivider()
                PreferenceChoice(stringResource(R.string.digest_country), listOf<Region?>(null) + COUNTRIES,
                    s.digestRegion, { if (it == null) stringResource(R.string.where_i_am) else regionName(it) },
                    marker = {
                        if (it == null) Icon(painterResource(R.drawable.ic_location), null)
                        else CountryMark(it)
                    }) { r -> edit { it.copy(digestRegion = r) } }
                PreferenceDivider()
                PreferenceEditor(stringResource(R.string.digest_times), s.digestTimes.joinToString(" · ", transform = ::timeLabel)) {
                    DigestTimes(s.digestTimes, edit)
                }
            }
        }
    }
    PreferenceGroup {
        // Ege, Dec 22: the title only, no description.
        PreferenceToggle(stringResource(R.string.highlights_title), s.highlights, R.drawable.ic_feed) { v ->
            edit { it.copy(highlights = v) }
        }
    }
}

@Composable
private fun DigestTimes(times: List<Int>, edit: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    times.forEach { time ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable { editing = time }.heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_timer), null, Modifier.size(20.dp))
                Text(timeLabel(time), style = MaterialTheme.typography.titleMedium)
                Icon(painterResource(R.drawable.ic_edit), null, Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (times.size > 1) IconButton(onClick = {
                edit { if (it.digestTimes.size > 1) it.copy(digestTimes = it.digestTimes - time) else it }
            }) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove_time, timeLabel(time)))
            }
        }
        PreferenceDivider()
    }
    TextButton(onClick = { editing = -1 }) {
        Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.add_time))
    }
    editing?.let { original ->
        DisposableEffect(original, context) {
            val start = if (original < 0) 9 * 60 else original
            val picker = TimePickerDialog(context, { _, hour, minute ->
                edit { it.withDigestTime(original, hour * 60 + minute) }
            }, start / 60, start % 60, true)
            picker.setOnDismissListener { editing = null }
            picker.show()
            onDispose { picker.setOnDismissListener(null); picker.dismiss() }
        }
    }
}
