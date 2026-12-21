package com.ege.newswidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaDescription
import android.media.MediaMetadata
import android.media.PlaybackParams
import android.media.browse.MediaBrowser
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.service.media.MediaBrowserService
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Everything Pulse reads aloud: the audio briefing, the morning briefing and single articles. It plays in a media
 * service, so it goes on when the user leaves the screen or locks the phone, with controls in the app's bar, the
 * notification, the lock screen, headphones and the car.
 */
object Briefing {
    data class State(
        val index: Int,
        val total: Int,
        val title: String,
        /** What is playing, e.g. "Morning briefing" or the outlet of an article. */
        val label: String,
        val playing: Boolean,
        /** Waiting for the voice to make the next sentence. */
        val loading: Boolean = false,
        val posMs: Long = 0,
        val durMs: Long = 0,
        /** The natural voices can jump 15 seconds; the phone's voice only story by story. */
        val seekable: Boolean = false,
        val speed: Int = 100,
        /** When the sleep timer pauses playback (0: off). */
        val sleepAt: Long = 0,
        val sleepEnd: Boolean = false,
        val link: String = "",
    )

    enum class Kind { BRIEFING, MORNING, ARTICLE }

    val state = MutableStateFlow<State?>(null)
    internal var queue: List<Article> = emptyList()
    /** Prepared parts; when set, these are read instead of [queue]. */
    internal var script: List<Morning.Part>? = null
    internal var kind = Kind.BRIEFING
    internal var label = ""
    internal var startAt = 0

    private fun launch(context: Context, action: String) {
        val i = Intent(context, BriefingService::class.java).setAction(action)
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
    }

    fun start(context: Context, stories: List<Article>) {
        if (stories.isEmpty()) return
        queue = stories; script = null; kind = Kind.BRIEFING; label = context.getString(R.string.briefing)
        launch(context, BriefingService.PLAY)
    }

    fun startScript(context: Context, parts: List<Morning.Part>, from: Int = 0) {
        if (parts.isEmpty()) return
        script = parts; startAt = from; kind = Kind.MORNING; label = context.getString(R.string.morning)
        launch(context, BriefingService.PLAY_SCRIPT)
    }

    /** Reads one article, title first, and goes on in the background. */
    fun readArticle(context: Context, a: Article, paragraphs: List<String>) {
        Speech.scheduleDownload(context.applicationContext)
        val text = (listOf(Breaking.cleanTitle(a.title).trimEnd('.') + ".") + paragraphs).filter { it.isNotBlank() }.joinToString(" ")
        script = listOf(Morning.Part(a.title, text, a.link, a.source)); startAt = 0
        kind = Kind.ARTICLE; label = a.source.ifBlank { context.getString(R.string.reader_listen) }
        launch(context, BriefingService.PLAY_SCRIPT)
    }

    fun isReading(link: String) = state.value?.let { it.link == link && kind == Kind.ARTICLE } == true

    fun command(context: Context, action: String, extra: Int = 0) {
        context.startService(Intent(context, BriefingService::class.java).setAction(action).putExtra("v", extra))
    }
}

class BriefingService : MediaBrowserService() {
    companion object {
        const val PLAY = "play"
        const val TOGGLE = "toggle"
        const val NEXT = "next"
        const val PREV = "prev"
        const val STOP = "stop"
        /** Moves by the extra "v" in seconds, back when negative. */
        const val SEEK = "seek"
        /** Sets the speed to the extra "v" percent. */
        const val SPEED = "speed"
        /** Pauses after "v" minutes; -1 at the end of the story, 0 turns it off. */
        const val SLEEP = "sleep"
        /** Plays the stories a widget shows; the widget's id comes as an extra. */
        const val PLAY_WIDGET = "play_widget"
        /** The prepared parts set with [Briefing.startScript] or [Briefing.readArticle]. */
        const val PLAY_SCRIPT = "play_script"
        /** Today's morning briefing, from where the user left off (the "Listen" button on its notification). */
        const val PLAY_MORNING = "play_morning"
        private const val CHANNEL = "briefing"
        private const val ID = 3001
        /** Who may browse the briefing besides this app and the system: Android Auto and Assistant. */
        private val BROWSERS = setOf(
            "com.google.android.projection.gearhead", "com.google.android.autosimulator",
            "com.google.android.googlequicksearchbox", "com.google.android.wearable.app",
        )
    }

    private var tts: TextToSpeech? = null
    private val ttsReady = kotlinx.coroutines.CompletableDeferred<Boolean>()
    private var utterance = 0L
    private var settings = AppSettings()
    private var index = 0
    private var paused = false
    private var session: MediaSession? = null
    private var focus: AudioFocusRequest? = null
    private var noisyRegistered = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** A story's audio in a natural voice, filled piece by piece on the voice thread while it plays. */
    private class Pcm(val rate: Int, val engine: String) {
        @Volatile var data = FloatArray(rate * 20)
        @Volatile var size = 0
        @Volatile var done = false
        @Volatile var failed = false
        @Volatile var charsDone = 0
        var charsTotal = 1
        @Synchronized fun add(a: FloatArray) {
            if (size + a.size > data.size) data = data.copyOf(maxOf(data.size * 2, size + a.size))
            a.copyInto(data, size); size += a.size
        }
        @Synchronized fun snapshot() = data to size
        fun estimateSamples(): Long = if (done || charsDone == 0) size.toLong() else size.toLong() * charsTotal / charsDone
    }
    private val buffers = ConcurrentHashMap<Int, Pcm>()
    private val makers = ConcurrentHashMap<Int, Job>()
    private val voiceThread = Executors.newSingleThreadExecutor { r -> Thread(r, "pulse-voice") }.let { ex ->
        object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) = ex.execute(block)
        }
    }
    private var playJob: Job? = null
    private var track: AudioTrack? = null
    @Volatile private var seekBy = 0
    /** Where playback is in the current story, in samples. */
    @Volatile private var pos = 0L
    @Volatile private var natural: Pcm? = null
    private var sleepJob: Job? = null
    private var sleepAt = 0L
    private var sleepEnd = false

    /** Headphones unplugged or Bluetooth dropped: pause instead of reading out loud. */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { pause() }
    }

    override fun onCreate() {
        super.onCreate()
        setupSession()
    }

    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action == SERVICE_INTERFACE) super.onBind(intent) else null

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot? {
        if (!Decisions.current(this)) return null
        val ok = clientPackageName == packageName || clientUid == Process.SYSTEM_UID || clientPackageName in BROWSERS
        return if (ok) BrowserRoot("root", null) else null
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        val items = mutableListOf<MediaBrowser.MediaItem>()
        Morning.todays(this)?.takeIf { Morning.SHOWN }?.let { sc ->
            items += MediaBrowser.MediaItem(
                MediaDescription.Builder().setMediaId("morning").setTitle(getString(R.string.morning))
                    .setSubtitle(getString(R.string.morning_ready_text, sc.stories, sc.minutes)).build(),
                MediaBrowser.MediaItem.FLAG_PLAYABLE,
            )
        }
        result.sendResult(items)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Decisions.current(this)) { stopSelf(startId); return START_NOT_STICKY }
        handle(intent?.action, intent)
        return START_NOT_STICKY
    }

    private fun handle(action: String?, intent: Intent? = null) {
        val v = intent?.getIntExtra("v", 0) ?: 0
        when (action) {
            android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH ->
                searchQueue(intent?.getStringExtra(android.app.SearchManager.QUERY))
            PLAY -> begin(0)
            PLAY_SCRIPT -> begin(Briefing.startAt)
            PLAY_MORNING -> {
                Morning.clearNote(this)
                val sc = Morning.todays(this)
                if (sc == null) { if (Briefing.state.value == null) { foreground(); finish() }; return }
                Briefing.script = sc.parts; Briefing.kind = Briefing.Kind.MORNING; Briefing.label = getString(R.string.morning)
                begin(if (sc.pos in 1 until sc.parts.size - 1) sc.pos else 0)
            }
            PLAY_WIDGET -> {
                val id = intent?.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 0) ?: 0
                foreground()
                scope.launch {
                    val prefs = runCatching {
                        getAppWidgetState(this@BriefingService, PreferencesGlanceStateDefinition, GlanceAppWidgetManager(this@BriefingService).getGlanceIdBy(id))
                    }.getOrNull()
                    val q = prefs?.widgetSettings()?.sections.orEmpty().flatMap { decode(prefs?.get(Keys.items(it))) }
                    if (q.isEmpty()) { finish(); return@launch }
                    Briefing.queue = q; Briefing.script = null; Briefing.kind = Briefing.Kind.BRIEFING; Briefing.label = getString(R.string.briefing)
                    begin(0)
                }
            }
            NEXT -> go(index + 1)
            // Back: to the start of this story, or to the one before if it only just began.
            PREV -> go(if (natural != null && pos > (natural?.rate ?: 1) * 4L) index else (index - 1).coerceAtLeast(0))
            TOGGLE -> if (paused) resume() else pause()
            SEEK -> seek(v)
            SPEED -> setSpeed(v)
            SLEEP -> setSleep(v)
            STOP -> { foreground(); finish() }
            else -> if (Briefing.state.value == null) { foreground(); finish() }
        }
    }

    private fun total() = Briefing.script?.size ?: Briefing.queue.size

    private fun begin(from: Int) {
        paused = false
        clearBuffers()
        foreground()
        scope.launch {
            settings = runCatching { appStore.data.first().appSettings() }.getOrDefault(AppSettings())
            if (tts == null) initTts()
            go(from)
        }
    }

    private fun initTts() {
        tts = runCatching {
            TextToSpeech(this) { status -> ttsReady.complete(status == TextToSpeech.SUCCESS) }
        }.getOrNull()
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onError(id: String?) {
                scope.launch {
                    if (id?.startsWith("$utterance/") == true && !paused) playbackFailed()
                }
            }
            override fun onDone(id: String?) {
                scope.launch {
                    if (id == "$utterance/end" && !paused) finishedStory()
                }
            }
        })
    }

    private fun playbackFailed() {
        android.widget.Toast.makeText(this, R.string.playback_failed, android.widget.Toast.LENGTH_LONG).show()
        finish()
    }

    private fun finishedStory() {
        if (sleepEnd) {
            setSleep(0)
            if (index + 1 < total()) { index++; paused = true; publish(); foreground() } else finish()
            return
        }
        go(index + 1)
    }

    /** Starts story [i] from its beginning. */
    private fun go(i: Int) {
        if (i >= total()) { finish(); return }
        index = i.coerceAtLeast(0)
        paused = false
        playJob?.cancel()
        utterance++
        tts?.stop()
        natural = null; pos = 0; seekBy = 0
        if (Briefing.kind == Briefing.Kind.MORNING) Morning.savePos(this, index)
        buffers.keys.filter { it != index && it != index + 1 }.forEach { k -> makers.remove(k)?.cancel(); buffers.remove(k) }
        claimFocus()
        publish(loading = true)
        foreground()
        val at = index
        playJob = scope.launch {
            val text = textOf(at)
            if (index != at) return@launch
            if (text.isNullOrBlank()) { go(at + 1); return@launch }
            val pcm = make(at, text)
            if (pcm == null) {
                stopTrack()
                say(text)
                return@launch
            }
            natural = pcm
            val finished = try {
                play(at, pcm)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: IllegalStateException) {
                playbackFailed()
                return@launch
            } catch (_: IllegalArgumentException) {
                playbackFailed()
                return@launch
            }
            if (finished && index == at && !paused) finishedStory()
        }
    }

    private fun titleOf(i: Int) = Briefing.script?.getOrNull(i)?.title ?: Briefing.queue.getOrNull(i)?.title.orEmpty()
    private fun linkOf(i: Int) = Briefing.script?.getOrNull(i)?.link ?: Briefing.queue.getOrNull(i)?.link.orEmpty()

    /** What story [i] says; for news lists, by the briefing-length setting. */
    private suspend fun textOf(i: Int): String? {
        val raw = rawTextOf(i) ?: return null
        // Reader already handed us the language and title the user chose.
        if (Briefing.kind == Briefing.Kind.ARTICLE) return raw
        // A foreign story is read in Turkish when translation is on.
        return if (settings.translate && !Speech.turkish(raw)) Translate.toTurkish(raw) else raw
    }

    private suspend fun rawTextOf(i: Int): String? {
        Briefing.script?.let { return it.getOrNull(i)?.text }
        val a = Briefing.queue.getOrNull(i) ?: return null
        val head = listOf(a.source, Breaking.cleanTitle(a.title)).filter { it.isNotBlank() }.joinToString(". ")
        return when (settings.briefingLength) {
            BriefingLength.HEADLINES -> "$head."
            BriefingLength.SHORT -> {
                val more = a.summary.ifBlank {
                    withContext(Dispatchers.IO) {
                        TextCache.get(this@BriefingService, a)?.second?.paragraphs?.take(2)?.joinToString(" ").orEmpty()
                    }
                }.take(700)
                listOf(head, more).filter { it.isNotBlank() }.joinToString(". ")
            }
            BriefingLength.FULL -> {
                val paras = withContext(Dispatchers.IO) {
                    TextCache.get(this@BriefingService, a)?.second?.paragraphs ?: runCatching {
                        val (shown, r) = ArticleText.loadBest(a, emptyList(), settings.home)
                        if (r is ReadResult.Text) { TextCache.put(this@BriefingService, a, shown, r); r.paragraphs } else null
                    }.getOrNull()
                }
                (listOf("$head.") + (paras?.takeIf { it.isNotEmpty() } ?: listOf(a.summary))).filter { it.isNotBlank() }.joinToString(" ")
            }
        }
    }

    /**
     * Story [i] in the natural voice: the morning briefing's audio made ahead of time, else made here piece by piece
     * while it plays; null when the phone's voice reads it.
     */
    private fun make(i: Int, text: String): Pcm? {
        val engine = Speech.engine(this, settings, text) ?: return null
        buffers[i]?.takeIf { it.engine == engine.id && !it.failed }?.let { return it }
        val pcm = Pcm(engine.rate, engine.id)
        if (Briefing.kind == Briefing.Kind.MORNING) Morning.rendered(this, i, engine.id)?.let { pre ->
            pcm.add(pre); pcm.done = true; buffers[i] = pcm; prefetch(i + 1); return pcm
        }
        buffers[i] = pcm
        val pieces = Speech.pieces(text)
        pcm.charsTotal = pieces.sumOf { it.length }.coerceAtLeast(1)
        makers[i] = scope.launch(voiceThread) {
            try {
                for (p in pieces) {
                    ensureActive()
                    val t0 = SystemClock.elapsedRealtime()
                    val a = engine.synth(p)
                    Speech.learnPace(this@BriefingService, engine.id, (SystemClock.elapsedRealtime() - t0) / 1000f, a.size.toFloat() / engine.rate)
                    pcm.add(a)
                    pcm.add(FloatArray((engine.rate * Speech.pauseAfter(p)).toInt()))
                    pcm.charsDone += p.length
                }
                pcm.add(FloatArray(engine.rate * 4 / 10))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                android.util.Log.w("PulseVoice", "voice failed", e)
                pcm.failed = true
            } finally {
                pcm.done = true
                makers.remove(i)
            }
            withContext(Dispatchers.Main) { prefetch(i + 1) }
        }
        return pcm
    }

    /** Makes the next story's audio while this one plays. */
    private fun prefetch(i: Int) {
        if (i >= total() || buffers.containsKey(i) || i != index + 1) return
        scope.launch {
            val text = textOf(i) ?: return@launch
            if (i == index + 1 && !buffers.containsKey(i)) make(i, text)
        }
    }

    private fun trackFor(rate: Int): AudioTrack {
        track?.let { if (it.sampleRate == rate) return it; stopTrack() }
        val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(min, rate))
            .build()
        track = t
        applySpeed(t)
        return t
    }

    /** Faster or slower without changing the pitch. */
    private fun applySpeed(t: AudioTrack?) {
        t ?: return
        runCatching { t.playbackParams = PlaybackParams().setSpeed(settings.speechRate / 100f).setPitch(1f) }
    }

    /** Plays a story's audio as it's made; true when it played to the end. */
    private suspend fun play(i: Int, pcm: Pcm): Boolean {
        val t = trackFor(pcm.rate)
        runCatching { t.pause(); t.flush() }
        var at = 0
        var base = 0L
        var head0 = t.playbackHeadPosition.toLong()
        var lastHead = -1L
        var still = SystemClock.uptimeMillis()
        var lastPublish = 0L
        // A voice slower than speech on this phone gets a head start, so the story plays without stops.
        val pace = Speech.pace(this, pcm.engine)
        if (!pcm.done && pace > 0.95f) {
            val needSec = (Speech.pieces(textOf(i).orEmpty()).sumOf { it.length } / 14f * (1f - 1f / pace) + 1f).coerceIn(0f, 25f)
            while (scope.isActive && index == i && !pcm.done && pcm.size < needSec * pcm.rate) { publish(loading = true); delay(250) }
        }
        if (!paused) t.play()
        while (scope.isActive && index == i) {
            val jump = seekBy
            if (jump != 0) {
                seekBy = 0
                val target = (pos + jump.toLong() * pcm.rate).coerceIn(0L, pcm.size.toLong())
                runCatching { t.pause(); t.flush() }
                at = target.toInt(); base = target; head0 = t.playbackHeadPosition.toLong(); pos = target
                if (!paused) t.play()
                publish()
            }
            if (paused) { delay(60); still = SystemClock.uptimeMillis(); continue }
            if (t.playState != AudioTrack.PLAYSTATE_PLAYING) t.play()
            val (d, n) = pcm.snapshot()
            pos = (base + t.playbackHeadPosition - head0).coerceIn(0L, n.toLong())
            if (at < n) {
                val w = t.write(d, at, minOf(pcm.rate / 10, n - at), AudioTrack.WRITE_NON_BLOCKING)
                if (w < 0) { playbackFailed(); return false }
                if (w == 0) delay(15) else at += w
            } else if (pcm.done) {
                if (pcm.failed && n == 0) {
                    // The natural voice failed: the phone's voice reads this one.
                    natural = null
                    stopTrack()
                    val txt = textOf(i)
                    if (txt != null) { say(txt); return false }
                    return true
                }
                // Played out when the head reaches the end or stops moving.
                val h = t.playbackHeadPosition.toLong()
                if (h != lastHead) { lastHead = h; still = SystemClock.uptimeMillis() }
                if (pos >= n || SystemClock.uptimeMillis() - still > 700) return true
                delay(40)
            } else delay(25)
            val now = SystemClock.uptimeMillis()
            if (now - lastPublish > 500) { lastPublish = now; publish(loading = at >= n && !pcm.done && pos >= n - pcm.rate / 20) }
        }
        return false
    }

    private fun seek(seconds: Int) {
        if (Briefing.state.value == null) return
        if (natural != null) { seekBy += seconds; return }
        // The phone's voice: back starts the story again, forward goes to the next one.
        if (seconds < 0) go(index) else go(index + 1)
    }

    private fun setSpeed(v: Int) {
        if (v !in 50..300) return
        settings = settings.copy(speechRate = v)
        applySpeed(track)
        tts?.setSpeechRate(v / 100f)
        scope.launch { runCatching { editApp { it.copy(speechRate = v) } } }
        publish()
    }

    private fun setSleep(minutes: Int) {
        sleepJob?.cancel(); sleepJob = null
        sleepEnd = minutes == -1
        sleepAt = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
        if (minutes > 0) sleepJob = scope.launch {
            delay(minutes * 60_000L)
            sleepAt = 0; pause()
        }
        if (Briefing.state.value != null) publish()
    }

    private fun pause() {
        if (paused || Briefing.state.value == null) return
        paused = true
        if (natural != null) runCatching { track?.pause() } else tts?.stop()
        publish()
        foreground()
    }

    /** Only search the current queue. Never send a voice query to a feed provider. */
    private fun searchQueue(query: String?) {
        if (Briefing.state.value == null) return
        val term = Breaking.norm(query.orEmpty().trim())
        if (term.isEmpty()) return resume()
        (0 until total()).firstOrNull { term in Breaking.norm(titleOf(it)) }?.let { go(it) }
    }

    private fun resume() {
        if (!paused) return
        paused = false
        claimFocus()
        if (natural != null && playJob?.isActive == true) { runCatching { track?.play() }; publish(); foreground() }
        else go(index)
    }

    /** Headphone buttons, the lock screen and the car's controls work through the media session. */
    private fun setupSession() {
        session = MediaSession(this, "pulse-player").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    if (Briefing.state.value == null) { startSelfService(); handle(PLAY_MORNING) } else resume()
                }
                override fun onPlayFromSearch(query: String?, extras: Bundle?) = searchQueue(query)
                override fun onPause() { pause() }
                override fun onSkipToNext() { go(index + 1) }
                override fun onSkipToPrevious() { handle(PREV) }
                override fun onFastForward() { seek(15) }
                override fun onRewind() { seek(-15) }
                override fun onSeekTo(p: Long) {
                    val pcm = natural ?: return
                    seekBy += ((p - pos * 1000 / pcm.rate) / 1000).toInt()
                }
                override fun onStop() { finish() }
                override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
                    if (mediaId == "morning") { startSelfService(); handle(PLAY_MORNING) }
                }
            })
            isActive = true
        }
        sessionToken = session?.sessionToken
    }

    /** From the car, the service is only bound; started, it keeps playing when the car lets go. */
    private fun startSelfService() {
        runCatching { startService(Intent(this, BriefingService::class.java)) }
    }

    private fun claimFocus() {
        val am = getSystemService(AudioManager::class.java)
        if (focus == null && Build.VERSION.SDK_INT >= 26) {
            focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener { change ->
                    // A call or another app took the sound: pause, and let the user carry on.
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) scope.launch { pause() }
                }
                .build()
        }
        if (Build.VERSION.SDK_INT >= 26) focus?.let { am.requestAudioFocus(it) }
        if (!noisyRegistered) runCatching {
            val f = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, f, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(noisy, f)
            noisyRegistered = true
        }
    }

    /** Shares where playback is with the app's bar, the lock screen and the car. */
    private fun publish(loading: Boolean = false) {
        val n = total()
        if (n == 0) return
        val pcm = natural
        val rate = pcm?.rate ?: 1
        val posMs = if (pcm != null) pos * 1000 / rate else 0L
        val durMs = if (pcm != null) maxOf(pcm.estimateSamples() * 1000 / rate, posMs) else 0L
        val st = Briefing.State(
            index, n, titleOf(index), Briefing.label, !paused, loading, posMs, durMs, pcm != null,
            settings.speechRate, sleepAt, sleepEnd, linkOf(index),
        )
        Briefing.state.value = st
        session?.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY_FROM_SEARCH or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP or
                        PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_REWIND or PlaybackState.ACTION_PLAY_FROM_MEDIA_ID or
                        (if (pcm != null) PlaybackState.ACTION_SEEK_TO else 0L),
                )
                .setState(
                    if (paused) PlaybackState.STATE_PAUSED else if (loading) PlaybackState.STATE_BUFFERING else PlaybackState.STATE_PLAYING,
                    if (pcm != null) posMs else PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    if (paused || loading) 0f else settings.speechRate / 100f,
                )
                .build(),
        )
        session?.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, st.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, st.label)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, getString(R.string.app_name))
                .putLong(MediaMetadata.METADATA_KEY_DURATION, if (pcm?.done == true) durMs else -1L)
                .putLong(MediaMetadata.METADATA_KEY_TRACK_NUMBER, index + 1L)
                .putLong(MediaMetadata.METADATA_KEY_NUM_TRACKS, n.toLong())
                .build(),
        )
    }

    /** Speaks a story in the phone's voice; its last piece moves the briefing on when it ends. */
    private suspend fun say(text: String) {
        val engine = tts
        val ready = engine != null && kotlinx.coroutines.withTimeoutOrNull(10_000L) { ttsReady.await() } == true
        if (paused) return
        if (engine == null || !ready) return playbackFailed()
        val chunks = Speech.pieces(text, max = 3500).ifEmpty { listOf(" ") }
        Voice.prepare(engine, text.take(2000), settings.speechRate)
        chunks.forEachIndexed { i, c ->
            val id = if (i == chunks.lastIndex) "$utterance/end" else "$utterance/$i"
            val queue = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (engine.speak(c, queue, null, id) == TextToSpeech.ERROR) return playbackFailed()
        }
        publish()
    }

    private fun foreground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.briefing), NotificationManager.IMPORTANCE_LOW))
        fun action(a: String, code: Int, v: Int = 0) = PendingIntent.getService(
            this, code, Intent(this, BriefingService::class.java).setAction(a).putExtra("v", v),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun act(icon: Int, label: Int, pi: PendingIntent) =
            Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), getString(label), pi).build()
        val st = Briefing.state.value
        val playing = st?.playing != false
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(st?.title ?: getString(R.string.loading))
            .setContentText(st?.let { if (it.total > 1) "${it.label} · ${it.index + 1}/${it.total}" else it.label } ?: Briefing.label)
            .setOngoing(playing)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setDeleteIntent(action(STOP, 3))
            .addAction(act(R.drawable.ic_skip_previous, R.string.previous, action(PREV, 1)))
            .addAction(act(R.drawable.ic_replay, R.string.back15, action(SEEK, 5, -15)))
            .addAction(act(if (playing) R.drawable.ic_pause else R.drawable.ic_play, if (playing) R.string.pause else R.string.resume, action(TOGGLE, 4)))
            .addAction(act(R.drawable.ic_forward, R.string.ahead15, action(SEEK, 6, 15)))
            .addAction(act(R.drawable.ic_skip_next, R.string.next, action(NEXT, 2)))
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 2, 4))
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, n)
        }.onFailure { runCatching { nm.notify(ID, n) } }
        // Paused, the notification can be swiped away, which stops playback.
        if (!playing) stopForeground(STOP_FOREGROUND_DETACH)
    }

    private fun stopTrack() {
        val t = track ?: return
        track = null
        runCatching { t.pause(); t.flush(); t.release() }
    }

    private fun clearBuffers() {
        makers.values.forEach { it.cancel() }; makers.clear(); buffers.clear()
    }

    private fun finish() {
        utterance++
        playJob?.cancel()
        sleepJob?.cancel()
        sleepAt = 0; sleepEnd = false
        Briefing.state.value = null
        tts?.stop()
        stopTrack()
        clearBuffers()
        natural = null
        session?.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED, 0, 0f).build())
        if (Build.VERSION.SDK_INT >= 26) focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(ID)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        if (noisyRegistered) runCatching { unregisterReceiver(noisy) }
        if (Build.VERSION.SDK_INT >= 26) focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        session?.release()
        tts?.shutdown()
        stopTrack()
        Briefing.state.value = null
        super.onDestroy()
    }
}
