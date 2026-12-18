package com.ege.newswidget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.coroutines.launch

/** The widget's own settings. Opens when the widget is added, and from its settings icon. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        // If the user backs out while adding the widget, the launcher removes it.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        setContent {
            AppTheme {
                WidgetSettingsScreen(id, onGone = { finish() }) {
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    finish()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetSettingsScreen(appWidgetId: Int, onGone: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var initial by remember { mutableStateOf<WidgetSettings?>(null) }
    var s by remember { mutableStateOf(WidgetSettings()) }

    LaunchedEffect(appWidgetId) {
        // The widget may have been removed while its settings were open.
        val loaded = runCatching {
            val gid = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
            getAppWidgetState(context, PreferencesGlanceStateDefinition, gid).widgetSettings()
        }.getOrNull()
        if (loaded == null) onGone() else { s = loaded; initial = loaded }
    }

    fun save() = scope.launch {
        val gid = runCatching { GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId) }.getOrNull()
            ?: return@launch onGone()
        val old = initial
        val changed = old == null || old.topics != s.topics || old.count != s.count
        updateAppWidgetState(context, gid) { p ->
            p.put(s)
            if (changed) Region.entries.forEach { p.remove(Keys.items(it)) }
            p.remove(Keys.error)
        }
        NewsWidget().update(context, gid)
        Refresh.schedule(context)
        Refresh.now(context, appWidgetId)
        onSaved()
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.widget_settings)) }) },
        bottomBar = {
            Button(
                onClick = { save() },
                enabled = initial != null,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp),
            ) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            SectionTitle(stringResource(R.string.countries))
            Hint(stringResource(R.string.widget_countries_hint))
            RegionPicker(s.regions) { s = s.copy(regions = it) }

            SectionTitle(stringResource(R.string.topics))
            Hint(stringResource(R.string.widget_topics_hint))
            TopicPicker(s.topics) { s = s.copy(topics = it) }

            SectionTitle(stringResource(R.string.headlines_per_country))
            ChoiceChips(COUNT_OPTIONS, s.count, { "$it" }, { s = s.copy(count = it) })

            SectionTitle(stringResource(R.string.layout))
            ChoiceChips(WidgetLayout.entries, s.layout, { stringResource(it.labelRes) }, { s = s.copy(layout = it) })

            SectionTitle(stringResource(R.string.theme))
            ChoiceChips(
                WidgetTheme.entries, s.theme, { stringResource(it.labelRes) }, { s = s.copy(theme = it) },
                swatch = { t -> t.swatch?.let { Color(it) } },
            )

            SectionTitle(stringResource(R.string.opacity, s.opacity))
            Slider(
                value = s.opacity.toFloat(),
                onValueChange = { s = s.copy(opacity = (it / 10).toInt() * 10) },
                valueRange = 0f..100f,
                steps = 9,
            )

            SectionTitle(stringResource(R.string.text_size))
            ChoiceChips(TextSize.entries, s.textSize, { stringResource(it.labelRes) }, { s = s.copy(textSize = it) })

            SectionTitle(stringResource(R.string.show))
            SwitchRow(stringResource(R.string.show_header), s.showHeader) { s = s.copy(showHeader = it) }
            if (!s.showHeader) Hint(stringResource(R.string.header_hint))
            SwitchRow(stringResource(R.string.show_country_names), s.showSectionNames) { s = s.copy(showSectionNames = it) }
            SwitchRow(stringResource(R.string.show_thumbs), s.showThumbs) { s = s.copy(showThumbs = it) }
            SwitchRow(stringResource(R.string.show_source), s.showSource) { s = s.copy(showSource = it) }
            SwitchRow(stringResource(R.string.show_time), s.showTime) { s = s.copy(showTime = it) }

            SectionTitle(stringResource(R.string.title))
            OutlinedTextField(
                value = s.title,
                onValueChange = { s = s.copy(title = it.take(30)) },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.app_name)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
