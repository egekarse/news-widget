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
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * yazgı-tts-1 (Erkam Kavak, Apache License 2.0), converted to ONNX for Pulse and run on the phone: a talker writes
 * one 80 ms frame at a time, a small predictor fills each frame's codes, and the codec turns the frames into 24 kHz
 * audio. The model (about 150 MB) is downloaded once, on Wi-Fi, from Gözet's public voice repository (gozet-sesler,
 * branch v1) and checked against fixed SHA-256 sums. Phones that already have the files keep them.
 */
object YazgiVoice {
    const val RATE = 24000
    const val DEFAULT = "female-04"
    private const val BASE = "https://raw.githubusercontent.com/egekarse/gozet-sesler/v1/duru/"
    private const val SLOTS = 1024
    private const val N_FFT = 960
    private const val HOP = 240
    /** File name to SHA-256; filled from the export's SHA256SUMS. */
    private val FILES = YazgiFiles.SUMS

    private fun dir(ctx: Context) = File(ctx.filesDir, "yazgi")

    fun ready(ctx: Context) = FILES.keys.all { File(dir(ctx), it).exists() }

    private fun sha(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** [progress] gets the bytes in place so far, finished files included. */
    suspend fun ensure(ctx: Context, progress: (Long) -> Unit = {}): Boolean = withContext(Dispatchers.IO) {
        var done = 0L
        runCatching {
            for ((name, sum) in FILES) {
                val f = File(dir(ctx), name)
                if (f.exists()) {
                    if (runCatching { sha(f) == sum }.getOrDefault(false)) { done += f.length(); progress(done); continue }
                    // Do not keep a truncated or stale voice/model file; it can sound badly degraded.
                    check(f.delete())
                }
                f.parentFile?.mkdirs()
                val tmp = File(f.path + ".part")
                val c = URL(BASE + name).openConnection() as HttpURLConnection
                c.connectTimeout = 15_000; c.readTimeout = 30_000
                try {
                    if (c.responseCode != 200) error("HTTP ${c.responseCode}")
                    val start = done
                    c.inputStream.use { i -> tmp.outputStream().use { o -> VoicePacks.copy(i, o) { progress(start + it) } } }
                } finally { c.disconnect() }
                if (sha(tmp) != sum) { tmp.delete(); error("checksum $name") }
                check(tmp.renameTo(f))
                done += f.length()
            }
        }.onFailure { android.util.Log.w("PulseVoice", "yazgi download", it) }.isSuccess && ready(ctx)
    }

    private class Model(
        val prefill: OrtSession, val step: OrtSession, val head: OrtSession, val decoder: OrtSession,
        val chars: Map<Char, Long>, val silence: LongArray, val layers: Int, val heads: Int, val headDim: Int,
    )

    @Volatile private var model: Model? = null
    private val env by lazy { OrtEnvironment.getEnvironment().also { it.setTelemetry(false) } }
    private val voices = HashMap<String, FloatArray>()

    private fun load(ctx: Context): Model = model ?: synchronized(this) {
        model ?: run {
            val d = dir(ctx)
            val cfg = JSONObject(File(d, "yazgi.json").readText())
            val chars = cfg.getString("chars").mapIndexed { i, c -> c to (i + 2).toLong() }.toMap()
            val sil = cfg.getJSONArray("silence").let { a -> LongArray(a.length()) { a.getLong(it) } }
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            fun s(n: String) = env.createSession(File(d, n).path, opts)
            Model(s(YazgiFiles.PREFILL), s(YazgiFiles.STEP), s(YazgiFiles.HEAD), s(YazgiFiles.DECODER), chars, sil,
                cfg.getInt("layers"), cfg.getInt("heads"), cfg.getInt("head_dim")).also { model = it }
        }
    }

    private fun voice(ctx: Context, name: String): FloatArray = synchronized(voices) {
        voices.getOrPut(name) {
            val f = File(dir(ctx), "voices/$name.bin").takeIf { it.exists() } ?: File(dir(ctx), "voices/$DEFAULT.bin")
            val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            FloatArray(b.remaining()).also { b.get(it) }
        }
    }

    /** The model's characters: Turkish lowercase, numbers and abbreviations already in words. */
    private fun encode(m: Model, text: String): LongArray {
        val t = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC)
            .replace('I', 'ı').replace('İ', 'i').replace('’', '\'').replace('“', '"').replace('”', '"').replace('–', '-').replace('—', '-')
            .lowercase(java.util.Locale.forLanguageTag("tr")).split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
        return t.mapNotNull { m.chars[it] }.toLongArray()
    }

    /** Whole sentences packed into pieces of at most 300 characters, as the model was trained. */
    private fun chunks(text: String, max: Int = 300): List<String> {
        val sentences = mutableListOf<String>()
        for (part in text.trim().split(Regex("(?<=[.!?…])\\s+")).filter { it.isNotBlank() }) {
            var p = part
            while (p.length > max) {
                val cut = Regex("[,;:]\\s").findAll(p).map { it.range.last + 1 }.filter { it <= max }.lastOrNull()
                    ?: (p.lastIndexOf(' ', max).takeIf { it > 0 }?.plus(1) ?: max)
                sentences += p.substring(0, cut).trim(); p = p.substring(cut)
            }
            if (p.isNotBlank()) sentences += p.trim()
        }
        val out = mutableListOf<String>()
        for (s in sentences) if (out.isNotEmpty() && out.last().length + 1 + s.length <= max) out[out.lastIndex] = out.last() + " " + s else out += s
        return out
    }

    private fun gumbel(rnd: java.util.Random, n: Int) = FloatArray(n) { -ln(-ln(rnd.nextFloat().coerceIn(1e-10f, 1f).toDouble())).toFloat() }

    private fun OrtSession.Result.floats(i: Int): FloatArray {
        val b = (get(i) as OnnxTensor).floatBuffer; return FloatArray(b.remaining()).also { b.get(it) }
    }

    /** 24 kHz mono audio for a text, in the given built-in voice. */
    fun speak(ctx: Context, text: String, seed: Long = System.nanoTime()): FloatArray {
        val m = load(ctx)
        val v = voice(ctx, DEFAULT)
        val rnd = java.util.Random(seed)
        val L = m.layers; val H = m.heads; val D = m.headDim
        val kBuf = ByteBuffer.allocateDirect(L * H * SLOTS * D * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val vBuf = ByteBuffer.allocateDirect(L * H * SLOTS * D * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val keyBuf = ByteBuffer.allocateDirect(SLOTS).order(ByteOrder.nativeOrder())
        val shape = longArrayOf(L.toLong(), 1, H.toLong(), SLOTS.toLong(), D.toLong())
        val joined = ArrayList<LongArray>()   // frames of 16 codes
        val kc = OnnxTensor.createTensor(env, kBuf, shape)
        val vc = OnnxTensor.createTensor(env, vBuf, shape)
        val keys = OnnxTensor.createTensor(env, keyBuf, longArrayOf(1, 1, 1, SLOTS.toLong()), OnnxJavaType.BOOL)
        val vt = OnnxTensor.createTensor(env, FloatBuffer.wrap(v), longArrayOf(1, 4, (v.size / 4).toLong()))
        try {
            val pieces = chunks(TurkishText.spoken(text))
            for ((ci, piece) in pieces.withIndex()) {
                val ids = encode(m, piece)
                if (ids.isEmpty()) continue
                val (h0, P) = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())).use { tt ->
                    m.prefill.run(mapOf("tokens" to tt, "voice" to vt)).use { r ->
                        val kt = r[1] as OnnxTensor; val p = kt.info.shape[3].toInt()
                        val kf = kt.floatBuffer; val vf = (r[2] as OnnxTensor).floatBuffer
                        for (l in 0 until L) for (hh in 0 until H) {
                            val src = (l * H + hh) * p * D; val dst = (l * H + hh) * SLOTS * D
                            for (i in 0 until p * D) { kBuf.put(dst + i, kf.get(src + i)); vBuf.put(dst + i, vf.get(src + i)) }
                        }
                        r.floats(0) to p
                    }
                }
                for (i in 0 until SLOTS) keyBuf.put(i, if (i < P) 1 else 0)
                var h = h0
                var pos = P
                val frames = ArrayList<LongArray>()
                val maxFrames = minOf(40 + 2 * ids.size, SLOTS - P - 1)
                fun head(): LongArray? = OnnxTensor.createTensor(env, FloatBuffer.wrap(h), longArrayOf(1, h.size.toLong())).use { ht ->
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(gumbel(rnd, 2049)), longArrayOf(1, 2049)).use { g1 ->
                        OnnxTensor.createTensor(env, FloatBuffer.wrap(gumbel(rnd, 15 * 2048)), longArrayOf(15, 2048)).use { g2 ->
                            m.head.run(mapOf("h" to ht, "g1" to g1, "g2" to g2)).use { r ->
                                val stop = ((r[1] as OnnxTensor).value as BooleanArray)[0]
                                if (stop) null else { val lb = (r[0] as OnnxTensor).longBuffer; LongArray(lb.remaining()).also { lb.get(it) } }
                            }
                        }
                    }
                }
                var frame = head() ?: continue
                frames += frame
                while (frames.size < maxFrames) {
                    OnnxTensor.createTensor(env, LongBuffer.wrap(frame), longArrayOf(1, 16)).use { pt ->
                        OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(pos.toLong())), longArrayOf(1, 1)).use { post ->
                            m.step.run(mapOf("prev" to pt, "pos" to post, "kc" to kc, "vc" to vc, "keys" to keys)).use { r ->
                                h = r.floats(0)
                                val kn = (r[1] as OnnxTensor).floatBuffer; val vn = (r[2] as OnnxTensor).floatBuffer
                                for (l in 0 until L) for (hh in 0 until H) {
                                    val src = (l * H + hh) * D; val dst = ((l * H + hh) * SLOTS + pos) * D
                                    for (i in 0 until D) { kBuf.put(dst + i, kn.get(src + i)); vBuf.put(dst + i, vn.get(src + i)) }
                                }
                            }
                        }
                    }
                    keyBuf.put(pos, 1); pos++
                    frame = head() ?: break
                    frames += frame
                }
                joined += frames
                if (ci < pieces.lastIndex) {
                    val pause = if (piece.trimEnd().lastOrNull() in listOf('.', '!', '?', '…')) 0.35 else 0.2
                    repeat(maxOf(1, (pause * 12.5).roundToInt())) { joined += m.silence }
                }
            }
        } finally { kc.close(); vc.close(); keys.close(); vt.close() }
        if (joined.isEmpty()) return FloatArray(RATE / 10)
        return decode(m, joined)
    }

    private val window by lazy { FloatArray(N_FFT) { (0.5 - 0.5 * kotlin.math.cos(2 * Math.PI * it / N_FFT)).toFloat() } }

    /** Codes to audio: the decoder gives windowed frames, joined here by overlap-add. */
    private fun decode(m: Model, frames: List<LongArray>): FloatArray {
        val t = frames.size
        val codes = LongArray(16 * t)
        for (f in 0 until t) for (q in 0 until 16) codes[q * t + f] = frames[f][q]
        val out = OnnxTensor.createTensor(env, LongBuffer.wrap(codes), longArrayOf(1, 16, t.toLong())).use { ct ->
            m.decoder.run(mapOf("codes" to ct)).use { r -> val ti = (r[0] as OnnxTensor); ti.info.shape[2].toInt() to r.floats(0) }
        }
        val (nf, data) = out
        val length = (nf - 1) * HOP + N_FFT
        val y = FloatArray(length); val env2 = FloatArray(length)
        for (i in 0 until nf) for (n in 0 until N_FFT) {
            y[i * HOP + n] += data[n * nf + i]; env2[i * HOP + n] += window[n] * window[n]
        }
        val pad = (N_FFT - HOP) / 2
        val audio = FloatArray(nf * HOP) { y[pad + it] / maxOf(env2[pad + it], 1e-8f) }
        val fin = minOf(RATE / 100, audio.size / 2); val fout = minOf(RATE * 3 / 100, audio.size / 2)
        for (i in 0 until fin) audio[i] *= i / fin.toFloat()
        for (i in 0 until fout) audio[audio.size - 1 - i] *= i / fout.toFloat()
        return audio
    }
}
