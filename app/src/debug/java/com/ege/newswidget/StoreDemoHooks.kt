package com.ege.newswidget

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.datastore.preferences.core.edit
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Puts the emulator in the state a store picture needs. Debug source set only, and only with the
 * "store-demo" marker file, so neither the Play build nor a normal debug build can reach it.
 * Everything here goes through the app's own settings and notification code; no screen is drawn for the pictures.
 */
internal object StoreDemoHooks {
    fun handle(activity: MainActivity, intent: Intent?) {
        if (intent == null || Demo.content == null) return
        val app = activity.applicationContext
        if (intent.getBooleanExtra("demo_settings", false)) activity.lifecycleScope.launch {
            app.editApp {
                it.copy(
                    alertWords = listOf("milli takım", "yapay zekâ", "elektrikli otomobil"),
                    saved = listOf(StoreDemo.lead("ruzgar"), StoreDemo.lead("batarya")),
                    voice = VoiceEngine.EMA,
                    readerTheme = ReaderTheme.APP,
                    read = emptyList(),
                )
            }
        }
        intent.getStringExtra("demo_reader")?.let { scale ->
            activity.lifecycleScope.launch { app.editApp { it.copy(readerScale = scale.toInt()) } }
        }
        if (intent.getBooleanExtra("demo_unread", false)) activity.lifecycleScope.launch { app.editApp { it.copy(read = emptyList()) } }
        intent.getStringExtra("demo_open")?.let { slug ->
            activity.startActivity(OpenArticle.intent(activity, StoreDemo.lead(slug), reader = true))
        }
        // theme,layout,count, in the widget's own settings.
        intent.getStringExtra("demo_widget")?.let { spec ->
            val (theme, layout, count) = spec.split(',')
            activity.lifecycleScope.launch {
                GlanceAppWidgetManager(app).getGlanceIds(NewsWidget::class.java).forEach { id ->
                    updateAppWidgetState(app, id) { p ->
                        p.put(p.widgetSettings().copy(theme = WidgetTheme.valueOf(theme), layout = WidgetLayout.valueOf(layout), count = count.toInt()))
                    }
                    NewsWidget().update(app, id)
                    Refresh.now(app, GlanceAppWidgetManager(app).getAppWidgetId(id))
                }
            }
        }
        intent.getStringExtra("demo_wallpaper")?.let { name ->
            activity.lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    java.net.URL(StoreDemo.IMG + name).openStream().use { android.app.WallpaperManager.getInstance(app).setStream(it) }
                }.onFailure { android.util.Log.w("PulseTest", "wallpaper: $it") }
            }
        }
        // The app's own notifications, with the sample stories.
        if (intent.getBooleanExtra("demo_notices", false)) activity.lifecycleScope.launch {
            app.getSystemService(android.app.NotificationManager::class.java).cancelAll()
            val groups = StoreDemo.groups()
            // Follows what the app really sends: sport comes through a followed word, a story every outlet carries as breaking.
            Digest.post(app, listOf(0, 2, 3).map { groups[it] }.map { g -> Digest.Entry(g.first(), g.first().title, g) })
            Breaking.notify(app, groups[1], following = true)
            Breaking.notify(app, groups[4])
        }
    }
}
