package com.ege.newswidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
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
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlinx.coroutines.flow.first

/** An audio briefing: reads stories aloud one after another, also with the screen off. */
object Briefing {
    data class State(val index: Int, val total: Int, val title: String, val playing: Boolean)

    val state = MutableStateFlow<State?>(null)
    internal var queue: List<Article> = emptyList()
    /** The morning briefing's prepared parts; when set, these are read instead of [queue]. */
    internal var script: List<Morning.Part>? = null
    internal var startAt = 0

    fun start(context: Context, stories: List<Article>) {
        if (stories.isEmpty()) return
        queue = stories
        script = null
        val i = Intent(context, BriefingService::class.java).setAction(BriefingService.PLAY)
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
    }

    fun startScript(context: Context, parts: List<Morning.Part>, from: Int = 0) {
        if (parts.isEmpty()) return
        script = parts
        startAt = from
        val i = Intent(context, BriefingService::class.java).setAction(BriefingService.PLAY_SCRIPT)
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
    }

    fun command(context: Context, action: String) {
        context.startService(Intent(context, BriefingService::class.java).setAction(action))
    }
}

class BriefingService : Service() {
    companion object {
        const val PLAY = "play"
        const val TOGGLE = "toggle"
        const val NEXT = "next"
        const val PREV = "prev"
        const val STOP = "stop"
        /** Plays the stories a widget shows; the widget's id comes as an extra. */
        const val PLAY_WIDGET = "play_widget"
        /** The prepared parts set with [Briefing.startScript]. */
        const val PLAY_SCRIPT = "play_script"
        /** Today's morning briefing, from where the user left off (the "Listen" button on its notification). */
        const val PLAY_MORNING = "play_morning"
        private const val CHANNEL = "briefing"
        private const val ID = 3001
    }

    private var tts: TextToSpeech? = null
    /** The EMA Lightning voice: the part being played, its audio output, and parts already made. */
    private var emaJob: kotlinx.coroutines.Job? = null
    private var track: AudioTrack? = null
    private var useEmaVoice = true
    private val emaAudio = java.util.concurrent.ConcurrentHashMap<Int, FloatArray>()
    private val emaThread = java.util.concurrent.Executors.newSingleThreadExecutor().let { ex ->
        object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) = ex.execute(block)
        }
    }
    private var ready = false
    private var index = 0
    private var speed = 100
    private var length = BriefingLength.SHORT
    private var home = Region.TURKIYE
    private var paused = false
    private var session: MediaSession? = null
    private var focus: AudioFocusRequest? = null
    private var noisyRegistered = false
    /** Headphones unplugged or Bluetooth dropped: pause instead of reading out loud. */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { pause() }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PLAY -> { Briefing.script = null; index = 0; paused = false; foreground(); if (ready) speakCurrent() else init() }
            PLAY_SCRIPT -> { index = Briefing.startAt; paused = false; foreground(); if (ready) speakCurrent() else init() }
            PLAY_MORNING -> {
                paused = false
                foreground()
                Morning.clearNote(this)
                val sc = Morning.todays(this)
                if (sc == null) finish() else {
                    Briefing.script = sc.parts
                    index = if (sc.pos in 1 until sc.parts.size - 1) sc.pos else 0
                    if (ready) speakCurrent() else init()
                }
            }
            PLAY_WIDGET -> {
                Briefing.script = null
                index = 0
                paused = false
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
            NEXT -> { index++; paused = false; speakCurrent() }
            PREV -> { index = (index - 1).coerceAtLeast(0); paused = false; speakCurrent() }
            TOGGLE -> if (paused) { paused = false; claimMediaButtons(); speakCurrent() } else pause()
            STOP -> finish()
        }
        return START_NOT_STICKY
    }

    private fun pause() {
        if (paused || Briefing.state.value == null) return
        paused = true
        tts?.stop()
        stopEma()
        Briefing.state.value = Briefing.state.value?.copy(playing = false)
        foreground()
    }

    /** Headphone buttons, the lock screen and car controls work through the media session. */
    private fun setupMedia() {
        if (session != null) return
        session = MediaSession(this, "lahza-briefing").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { paused = false; speakCurrent() }
                override fun onPause() { pause() }
                override fun onSkipToNext() { index++; paused = false; speakCurrent() }
                override fun onSkipToPrevious() { index = (index - 1).coerceAtLeast(0); paused = false; speakCurrent() }
                override fun onStop() { finish() }
            })
            isActive = true
        }
        claimMediaButtons()
        val am = getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                )
                .setOnAudioFocusChangeListener { change ->
                    // A call or another app took the sound: pause, and let the user carry on.
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause()
                }
                .build()
            focus?.let { am.requestAudioFocus(it) }
        }
        runCatching {
            val f = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, f, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(noisy, f)
            noisyRegistered = true
        }
    }

    /**
     * Speech is played by the phone's speech engine, not by this app, so Android would send headphone
     * buttons elsewhere. A moment of silence played here makes this the app that gets them.
     */
    private fun claimMediaButtons() {
        runCatching {
            val rate = 22050
            val samples = rate / 4
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples * 2)
                .build()
            track.write(ShortArray(samples), 0, samples)
            track.play()
            scope.launch { kotlinx.coroutines.delay(400); runCatching { track.stop() }; track.release() }
        }
    }

    private fun updateSession(playing: Boolean, title: String) {
        val ms = session ?: return
        ms.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP,
                )
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
        ms.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.briefing))
                .build(),
        )
    }

    private fun init() {
        scope.launch {
            runCatching { appStore.data.first().appSettings() }.getOrNull()?.let {
                speed = it.speechRate; length = it.briefingLength; home = it.home; useEmaVoice = it.emaVoice
            }
        }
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
        if (id == "story$index" && !paused) { index++; speakCurrent() }
    }

    private fun speakCurrent() {
        Briefing.script?.let { parts ->
            Morning.savePos(this, index)
            val p = parts.getOrNull(index) ?: return finish()
            val engine = tts ?: return
            setupMedia()
            engine.stop()
            Briefing.state.value = Briefing.State(index, parts.size, p.title, true)
            updateSession(true, p.title)
            foreground()
            if (ema(p.text)) playEma(parts) else { stopEma(); say(engine, listOf(p.text)) }
            return
        }
        val q = Briefing.queue
        val a = q.getOrNull(index) ?: return finish()
        val engine = tts ?: return
        setupMedia()
        engine.stop()
        Briefing.state.value = Briefing.State(index, q.size, a.title, true)
        updateSession(true, a.title)
        foreground()
        val head = listOf(a.source, a.title).filter { it.isNotBlank() }.joinToString(". ")
        when (length) {
            BriefingLength.HEADLINES -> say(engine, listOf(head))
            BriefingLength.SHORT -> {
                // The feed's summary, or the start of the article if it was downloaded for offline reading.
                val more = a.summary.ifBlank {
                    TextCache.get(this, a)?.second?.paragraphs?.take(2)?.joinToString(" ").orEmpty()
                }.take(700)
                say(engine, listOf(listOf(head, more).filter { it.isNotBlank() }.joinToString(". ")))
            }
            BriefingLength.FULL -> {
                val at = index
                scope.launch {
                    // The whole article where the outlet gives it freely; else its summary.
                    val paras = TextCache.get(this@BriefingService, a)?.second?.paragraphs ?: withContext(Dispatchers.IO) {
                        runCatching {
                            val (shown, r) = ArticleText.loadBest(a, emptyList(), home)
                            if (r is ReadResult.Text) { TextCache.put(this@BriefingService, a, shown, r); r.paragraphs } else null
                        }.getOrNull()
                    }
                    if (index != at || paused) return@launch
                    say(engine, listOf(head) + (paras?.takeIf { it.isNotEmpty() } ?: listOf(a.summary)).filter { it.isNotBlank() })
                }
            }
        }
    }

    private fun ema(text: String) = useEmaVoice && EmaVoice.ready(this) && Voice.localeOf(text).language == "tr"

    private fun makeEma(i: Int, parts: List<Morning.Part>): FloatArray? = emaAudio[i] ?: runCatching {
        EmaVoice.speak(this, parts[i].text, speed / 100f)
    }.onFailure { android.util.Log.w("PulseVoice", "EMA failed", it) }.getOrNull()?.also { emaAudio[i] = it }

    /** Plays the current part in the EMA voice; the next one is made while this one plays. */
    private fun playEma(parts: List<Morning.Part>) {
        stopEma()
        val at = index
        emaJob = scope.launch {
            val pcm = withContext(emaThread) { makeEma(at, parts) }
            if (index != at || paused) return@launch
            if (pcm == null) { tts?.let { say(it, listOf(parts[at].text)) }; return@launch }
            if (at + 1 < parts.size && ema(parts[at + 1].text)) scope.launch(emaThread) { makeEma(at + 1, parts) }
            emaAudio.keys.filter { it < at - 1 }.forEach { emaAudio.remove(it) }
            val done = withContext(Dispatchers.IO) { writeOut(pcm) }
            if (done && index == at && !paused) { index++; speakCurrent() }
        }
    }

    /** Plays 48 kHz audio to the end; false if it was stopped. */
    private suspend fun writeOut(pcm: FloatArray): Boolean {
        val min = AudioTrack.getMinBufferSize(EmaVoice.RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(EmaVoice.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(min, EmaVoice.RATE * 4 / 2))
            .build()
        track = t
        return try {
            t.play()
            var at = 0
            while (at < pcm.size) {
                if (track !== t) return false
                val n = t.write(pcm, at, minOf(4800, pcm.size - at), AudioTrack.WRITE_BLOCKING)
                if (n <= 0) return false
                at += n
            }
            while (track === t && t.playbackHeadPosition < pcm.size) kotlinx.coroutines.delay(50)
            track === t
        } catch (e: Exception) {
            false
        } finally {
            runCatching { t.release() }
            if (track === t) track = null
        }
    }

    private fun stopEma() {
        emaJob?.cancel()
        emaJob = null
        val t = track
        track = null
        runCatching { t?.pause(); t?.flush(); t?.release() }
    }

    /** Speaks the parts in order; only the last one moves the briefing on when it ends. */
    private fun say(engine: TextToSpeech, parts: List<String>) {
        val chunks = parts.flatMap { p -> p.chunked(3500) }.ifEmpty { listOf(" ") }
        Voice.prepare(engine, chunks.joinToString(" ").take(2000), speed)
        chunks.forEachIndexed { i, c ->
            val id = if (i == chunks.lastIndex) "story$index" else "part$index-$i"
            engine.speak(c, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, id)
        }
    }

    private fun foreground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.briefing), NotificationManager.IMPORTANCE_LOW))
        fun action(a: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, BriefingService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE,
        )
        val st = Briefing.state.value
        st?.let { updateSession(it.playing, it.title) }
        val playing = st?.playing != false
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.briefing) + (st?.let { " · ${it.index + 1}/${it.total}" } ?: ""))
            .setContentText(st?.title ?: getString(R.string.loading))
            .setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .addAction(Notification.Action.Builder(null, getString(R.string.previous), action(PREV, 1)).build())
            .addAction(Notification.Action.Builder(null, getString(if (playing) R.string.pause else R.string.resume), action(TOGGLE, 4)).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.next), action(NEXT, 2)).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.reader_stop), action(STOP, 3)).build())
            .apply {
                session?.let { setStyle(Notification.MediaStyle().setMediaSession(it.sessionToken).setShowActionsInCompactView(0, 1, 2)) }
            }
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(ID, n)
    }

    private fun finish() {
        Briefing.state.value = null
        tts?.stop()
        stopEma()
        emaAudio.clear()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        if (noisyRegistered) runCatching { unregisterReceiver(noisy) }
        if (Build.VERSION.SDK_INT >= 26) focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        session?.release()
        tts?.shutdown()
        Briefing.state.value = null
        super.onDestroy()
    }
}
