package com.ege.newswidget

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.security.MessageDigest
import kotlin.math.roundToInt

/**
 * EMA Lightning (Canberk Aslan, Apache License 2.0): a 34 MB Turkish voice that runs on the phone.
 * The model is downloaded once from Gözet's public voice repository (gozet-sesler, branch v1, checked against
 * fixed SHA-256 sums; versions before 1028 read news-widget's "models" branch, which stays as it is) and runs offline with ONNX Runtime: letters to durations, then a frame
 * timeline to sound in four steps, then 48 kHz audio. Where it isn't ready, the phone's voice reads.
 */
object EmaVoice {
    const val RATE = 48000
    private const val BASE = "https://raw.githubusercontent.com/egekarse/gozet-sesler/v1/ekin/"
    private val FILES = mapOf(
        "text.onnx" to "2d132752fe13de5d3238b6979bc1711e1410720095104ca144d6bf05f470265c",
        "sound.onnx" to "628f95112fc30b4321eecacea50ea6fdff21540d82b29252579d249f91dccf17",
        "decoder.onnx" to "c5a5bce0aa7ece7670aa1a63c98a15e48457031ad03c0f42b9f6d19effe32b46",
    )
    private const val MAX_WORD_FRAMES = 250L
    private const val MAX_FRAMES = 3000

    /** Wi-Fi or another connection that isn't charged by the megabyte. */
    fun unmetered(ctx: Context): Boolean {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        return !cm.isActiveNetworkMetered
    }

    private fun dir(ctx: Context) = File(ctx.filesDir, "ema")

    fun ready(ctx: Context) = FILES.keys.all { File(dir(ctx), it).length() > 1_000_000 } && File(dir(ctx), "ema.json").exists()

    private fun sha(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fetch(url: String, to: File, progress: (Long) -> Unit = {}) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            c.inputStream.use { i -> to.outputStream().use { o -> VoicePacks.copy(i, o, progress) } }
        } finally { c.disconnect() }
    }

    /** Downloads the model once (about 35 MB). True when it's ready. [progress] gets the bytes in place so far. */
    suspend fun ensure(ctx: Context, progress: (Long) -> Unit = {}): Boolean = withContext(Dispatchers.IO) {
        if (ready(ctx)) return@withContext true
        var done = 0L
        runCatching {
            val d = dir(ctx).apply { mkdirs() }
            for ((name, sum) in FILES) {
                val f = File(d, name)
                if (f.exists() && f.length() > 1_000_000) { done += f.length(); progress(done); continue }
                val tmp = File(d, "$name.part")
                val start = done
                fetch(BASE + name, tmp) { progress(start + it) }
                done += tmp.length()
                if (sha(tmp) != sum) { tmp.delete(); error("checksum") }
                tmp.renameTo(f)
            }
            val cfg = File(d, "ema.json.part")
            fetch(BASE + "ema.json", cfg)
            JSONObject(cfg.readText()) // must parse
            cfg.renameTo(File(d, "ema.json"))
        }
        ready(ctx)
    }

    private class Model(val text: OrtSession, val sound: OrtSession, val decoder: OrtSession, val stoi: Map<Char, Long>,
                        val vocab: Set<Char>, val steps: Int, val latent: Int, val hop: Int)

    @Volatile private var model: Model? = null
    private val env by lazy { OrtEnvironment.getEnvironment().also { it.setTelemetry(false) } }

    private fun load(ctx: Context): Model = model ?: synchronized(this) {
        model ?: run {
            val d = dir(ctx)
            val cfg = JSONObject(File(d, "ema.json").readText())
            val v = cfg.getJSONArray("vocab")
            val stoi = HashMap<Char, Long>()
            val chars = HashSet<Char>()
            for (i in 0 until v.length()) v.getString(i).takeIf { it.length == 1 }?.let { stoi[it[0]] = i.toLong(); chars += it[0] }
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            Model(
                env.createSession(File(d, "text.onnx").path, opts), env.createSession(File(d, "sound.onnx").path, opts),
                env.createSession(File(d, "decoder.onnx").path, opts), stoi, chars,
                cfg.getJSONArray("times").length(), cfg.getInt("latent_dim"), cfg.getInt("hop"),
            ).also { model = it }
        }
    }

    private fun longs(a: LongArray, vararg shape: Long) = OnnxTensor.createTensor(env, LongBuffer.wrap(a), shape)
    private fun floats(a: FloatArray, vararg shape: Long) = OnnxTensor.createTensor(env, FloatBuffer.wrap(a), shape)
    private fun bools(n: Int) = OnnxTensor.createTensor(
        env, ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder()).apply { repeat(n) { put(1) }; rewind() },
        longArrayOf(1, n.toLong()), OnnxJavaType.BOOL,
    )

    private fun OrtSession.Result.floats(i: Int): FloatArray {
        val b = (get(i) as OnnxTensor).floatBuffer
        return FloatArray(b.remaining()).also { b.get(it) }
    }

    /** Text as the model reads it: numbers and abbreviations in words, its own alphabet. */
    fun prepare(ctx: Context, text: String): String = TurkishText.alphabet(TurkishText.spoken(text), load(ctx).vocab)

    /** 48 kHz mono audio for a text. [speed] 1.0 is normal. */
    fun speak(ctx: Context, text: String, speed: Float = 1f, seed: Long = System.nanoTime()): FloatArray {
        val m = load(ctx)
        val rnd = java.util.Random(seed)
        val out = ArrayList<FloatArray>()
        for ((piece, pause) in TurkishText.chunks(prepare(ctx, text), speed)) {
            out += piece(m, piece, speed, rnd)
            if (pause > 0) out += FloatArray((RATE * pause).roundToInt())
        }
        val all = FloatArray(out.sumOf { it.size })
        var at = 0
        for (a in out) { a.copyInto(all, at); at += a.size }
        return all
    }

    private fun piece(m: Model, text: String, speed: Float, rnd: java.util.Random): FloatArray {
        val n = text.length
        val ids = LongArray(n) { m.stoi[text[it]] ?: 1L }
        val cw = LongArray(n); val wstart = LongArray(n)
        var word = -1; var start = 0
        for (i in 0 until n) {
            if (text[i] != ' ' && (i == 0 || text[i - 1] == ' ')) { if (i > 0) word++ else word = 0; start = i }
            if (word < 0) word = 0
            cw[i] = word.toLong(); wstart[i] = start.toLong()
        }
        val words = (cw.lastOrNull() ?: 0L).toInt() + 1
        val (h, dur) = longs(ids, 1, n.toLong()).use { idt ->
            bools(n).use { mt -> m.text.run(mapOf("ids" to idt, "mask" to mt)).use { r -> r.floats(0) to r.floats(1) } }
        }
        for (i in dur.indices) dur[i] /= speed
        // Frames per word, then each frame's word and its place inside that word.
        val perWord = DoubleArray(words)
        for (i in 0 until n) perWord[cw[i].toInt()] += dur[i].toDouble()
        val counts = LongArray(words) { perWord[it].roundToInt().toLong().coerceIn(1L, MAX_WORD_FRAMES) }
        val total = counts.sum().toInt().coerceAtMost(MAX_FRAMES)
        val fw = LongArray(total); val fp = FloatArray(total)
        var f = 0; var before = 0L
        loop@ for (w in 0 until words) {
            for (k in 0 until counts[w]) {
                if (f >= total) break@loop
                fw[f] = w.toLong(); fp[f] = (k.toDouble() / counts[w].toDouble()).toFloat(); f++
            }
            before += counts[w]
        }
        val noise = FloatArray(m.steps * total * m.latent) { rnd.nextGaussian().toFloat() }
        val d = h.size / n
        val latents = floats(h, 1, n.toLong(), d.toLong()).use { ht ->
            floats(dur, 1, n.toLong()).use { dt -> bools(n).use { mt -> longs(cw, 1, n.toLong()).use { ct ->
                longs(wstart, 1, n.toLong()).use { wt -> longs(fw, 1, total.toLong()).use { fwt ->
                    floats(fp, 1, total.toLong()).use { fpt -> bools(total).use { fmt ->
                        floats(noise, 1, m.steps.toLong(), total.toLong(), m.latent.toLong()).use { nt ->
                            m.sound.run(mapOf("h" to ht, "dur" to dt, "mask" to mt, "cw" to ct, "wstart" to wt,
                                "fw" to fwt, "fp" to fpt, "fmask" to fmt, "noise" to nt)).use { it.floats(0) }
                        } } } } } } } }
        }
        // [1, T, latent] to [1, latent, T] for the decoder.
        val z = FloatArray(latents.size)
        for (t in 0 until total) for (c in 0 until m.latent) z[c * total + t] = latents[t * m.latent + c]
        val audio = floats(z, 1, m.latent.toLong(), total.toLong()).use { zt -> m.decoder.run(mapOf("z" to zt)).use { it.floats(0) } }
        return audio.copyOf(minOf(audio.size, total * m.hop))
    }
}
