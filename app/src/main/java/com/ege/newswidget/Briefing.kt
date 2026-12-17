package com.ege.newswidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlinx.coroutines.flow.first

/** An audio briefing: reads stories aloud one after another, also with the screen off. */
object Briefing {
    data class State(val index: Int, val total: Int, val title: String, val playing: Boolean)

    val state = MutableStateFlow<State?>(null)
    internal var queue: List<Article> = emptyList()

    fun start(context: Context, stories: List<Article>) {
        if (stories.isEmpty()) return
        queue = stories
        val i = Intent(context, BriefingService::class.java).setAction(BriefingService.PLAY)
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
    }

    fun command(context: Context, action: String) {
        context.startService(Intent(context, BriefingService::class.java).setAction(action))
    }
}

class BriefingService : Service() {
    companion object {
        const val PLAY = "play"
        const val NEXT = "next"
        const val PREV = "prev"
        const val STOP = "stop"
        /** Plays the stories a widget shows; the widget's id comes as an extra. */
        const val PLAY_WIDGET = "play_widget"
        private const val CHANNEL = "briefing"
        private const val ID = 3001
    }

    private var tts: TextToSpeech? = null
    private var ready = false
    private var index = 0
    private var speed = 100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PLAY -> { index = 0; foreground(); if (ready) speakCurrent() else init() }
            PLAY_WIDGET -> {
                index = 0
                foreground()
                val id = intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
                scope.launch {
                    val prefs = runCatching {
                        getAppWidgetState(
                            this@BriefingService, PreferencesGlanceStateDefinition,
                            GlanceAppWidgetManager(this@BriefingService).getGlanceIdBy(id),
                        )
                    }.getOrNull()
                    val s = prefs?.widgetSettings()
                    Briefing.queue = s?.regions.orEmpty().flatMap { decode(prefs?.get(Keys.items(it))) }
                    if (Briefing.queue.isEmpty()) finish() else if (ready) speakCurrent() else init()
                }
            }
            NEXT -> { index++; speakCurrent() }
            PREV -> { index = (index - 1).coerceAtLeast(0); speakCurrent() }
            STOP -> finish()
        }
        return START_NOT_STICKY
    }

    private fun init() {
        scope.launch { speed = runCatching { appStore.data.first().appSettings().speechRate }.getOrDefault(100) }
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onError(id: String?) { next(id) }
                    override fun onDone(id: String?) { next(id) }
                })
                speakCurrent()
            } else finish()
        }
    }

    private fun next(id: String?) {
        if (id == "story$index") { index++; speakCurrent() }
    }

    private fun speakCurrent() {
        val q = Briefing.queue
        val a = q.getOrNull(index) ?: return finish()
        val engine = tts ?: return
        // The feed's summary, or the start of the article if it was downloaded for offline reading.
        val more = a.summary.ifBlank {
            TextCache.get(this, a)?.second?.paragraphs?.take(2)?.joinToString(" ").orEmpty()
        }.take(700)
        val text = listOf(a.source, a.title, more).filter { it.isNotBlank() }.joinToString(". ")
        Voice.prepare(engine, text, speed)
        engine.stop()
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "story$index")
        Briefing.state.value = Briefing.State(index, q.size, a.title, true)
        foreground()
    }

    private fun foreground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.briefing), NotificationManager.IMPORTANCE_LOW))
        fun action(a: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, BriefingService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE,
        )
        val st = Briefing.state.value
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.briefing) + (st?.let { " · ${it.index + 1}/${it.total}" } ?: ""))
            .setContentText(st?.title ?: getString(R.string.loading))
            .setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .addAction(Notification.Action.Builder(null, getString(R.string.previous), action(PREV, 1)).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.next), action(NEXT, 2)).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.reader_stop), action(STOP, 3)).build())
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(ID, n)
    }

    private fun finish() {
        Briefing.state.value = null
        tts?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        tts?.shutdown()
        Briefing.state.value = null
        super.onDestroy()
    }
}
