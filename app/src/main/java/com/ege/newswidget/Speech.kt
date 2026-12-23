package com.ege.newswidget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Picks the voice that reads a text and splits texts into the pieces that are made one after another, so playback
 * can start after the first sentence. The natural voices (yazgı, EMA) run on the phone, offline, and read Turkish;
 * anything else, or anything before a model has downloaded, goes to the phone's own voice.
 */
object Speech {
    class Engine(val id: String, val rate: Int, val synth: (String) -> FloatArray)

    /** How long a voice takes per second of audio on this phone (above 1: slower than it speaks), learned as it runs. */
    fun pace(ctx: Context, engine: String): Float = ctx.getSharedPreferences("voice", Context.MODE_PRIVATE).getFloat("pace:$engine", 0.8f)

    fun learnPace(ctx: Context, engine: String, seconds: Float, audio: Float) {
        if (audio < 1f) return
        val p = ctx.getSharedPreferences("voice", Context.MODE_PRIVATE)
        val now = seconds / audio
        p.edit().putFloat("pace:$engine", p.getFloat("pace:$engine", now) * 0.7f + now * 0.3f).apply()
    }

    fun turkish(text: String) = Voice.localeOf(text).language == "tr"

    /** The natural voice for this text, or null for the phone's voice. */
    fun engine(ctx: Context, s: AppSettings, text: String): Engine? {
        if (!turkish(text)) return null
        val yazgi = Engine("yazgi:${YazgiVoice.DEFAULT}", YazgiVoice.RATE) { YazgiVoice.speak(ctx, it) }
        val ema = Engine("ema", EmaVoice.RATE) { EmaVoice.speak(ctx, it) }
        return when (s.voice) {
            VoiceEngine.YAZGI -> if (YazgiVoice.ready(ctx)) yazgi else if (EmaVoice.ready(ctx)) ema else null
            VoiceEngine.EMA -> if (EmaVoice.ready(ctx)) ema else null
            VoiceEngine.PHONE -> null
        }
    }

    /** Whole sentences, packed into pieces of up to [max] characters; a sentence break needs a capital after it. */
    fun pieces(text: String, max: Int = 260): List<String> {
        val sentences = mutableListOf<String>()
        for (part in text.trim().split(Regex("(?<=[.!?…:])\\s+(?=[\"'“(]?[A-ZÇĞİÖŞÜ0-9])")).filter { it.isNotBlank() }) {
            var p = part.trim()
            while (p.length > max) {
                val cut = Regex("[,;]\\s").findAll(p).map { it.range.last + 1 }.filter { it in 40..max }.lastOrNull()
                    ?: (p.lastIndexOf(' ', max).takeIf { it > 0 }?.plus(1) ?: max)
                sentences += p.substring(0, cut).trim(); p = p.substring(cut).trim()
            }
            if (p.isNotBlank()) sentences += p
        }
        val out = mutableListOf<String>()
        for (s in sentences) {
            // The first piece stays short so the voice starts quickly.
            val limit = if (out.size <= 1) max / 2 else max
            if (out.isNotEmpty() && out.last().length + 1 + s.length <= limit) out[out.lastIndex] = out.last() + " " + s else out += s
        }
        return out
    }

    /** The breath after a piece: longer after a full stop. */
    fun pauseAfter(piece: String) = if (piece.trimEnd().lastOrNull() in listOf('.', '!', '?', '…')) 0.35f else 0.2f

    /** Downloads the selected natural voice once, on Wi-Fi. */
    fun scheduleDownload(ctx: Context, voice: VoiceEngine? = null) {
        val chosen = voice ?: return
        VoicePacks.download(ctx, chosen, mobileData = false)
    }
}

class VoiceDownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val voice = inputData.getString(VOICE)?.let { name -> VoiceEngine.entries.firstOrNull { it.name == name } }
            ?: applicationContext.appStore.data.first().appSettings().voice
        // An automatic download waits for the person's agreement; a download they started is their own choice.
        if (!inputData.getBoolean(CHOSEN, false) && !Decisions.current(applicationContext)) return Result.retry()
        if (voice == VoiceEngine.PHONE) return Result.success()
        // The download reports bytes from its own thread; progress goes to WorkManager twice a second.
        val bytes = java.util.concurrent.atomic.AtomicLong(0L)
        val report: (Long) -> Unit = { done -> bytes.set(done) }
        val ok = kotlinx.coroutines.coroutineScope {
            val ticker = launch {
                while (true) {
                    setProgress(androidx.work.workDataOf(DONE to bytes.get()))
                    kotlinx.coroutines.delay(500)
                }
            }
            val done = when (voice) {
                VoiceEngine.YAZGI -> YazgiVoice.ensure(applicationContext, report)
                VoiceEngine.EMA -> EmaVoice.ensure(applicationContext, report)
                VoiceEngine.PHONE -> true
            }
            ticker.cancel()
            done
        }
        return when {
            ok -> Result.success()
            runAttemptCount >= 3 -> Result.failure()
            else -> Result.retry()
        }
    }

    companion object {
        const val VOICE = "voice"
        const val CHOSEN = "chosen"
        const val DONE = "done"
    }
}
