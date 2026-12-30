package com.ege.newswidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Small square pictures for the widget, saved as files because widgets can't load from the web. */
object Thumbs {
    private const val SIZE = 120

    fun file(context: Context, url: String) =
        File(context.filesDir, "thumbs").apply { mkdirs() }.resolve(url.hashCode().toUInt().toString() + ".jpg")

    /** The story's picture, or its outlet's icon. */
    fun urlFor(a: Article) = Rights.photo(a).ifBlank { a.icon }

    fun load(context: Context, a: Article): Bitmap? {
        val url = urlFor(a).ifBlank { return null }
        val f = file(context, url)
        // A smaller pixel format keeps big widgets under Android's memory limit for widgets.
        return if (f.exists()) BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }) else null
    }

    /** Downloads what's missing and clears pictures no story uses any more. Runs off the main thread. */
    fun fetch(context: Context, articles: List<Article>, keep: Set<String>) {
        for (a in articles) {
            val url = urlFor(a)
            if (url.isBlank()) continue
            val f = file(context, url)
            if (f.exists()) continue
            runCatching { save(download(url), f) }
        }
        val dir = File(context.filesDir, "thumbs")
        val wanted = keep.map { file(context, it).name }.toSet()
        dir.listFiles()?.filter { it.name !in wanted && System.currentTimeMillis() - it.lastModified() > 86_400_000L }
            ?.forEach { it.delete() }
    }

    private fun download(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Gozet")
        try {
            check(c.responseCode == 200)
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    private fun save(bytes: ByteArray, f: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= SIZE && bounds.outHeight / (sample * 2) >= SIZE) sample *= 2
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return
        val side = minOf(src.width, src.height)
        val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val out = Bitmap.createScaledBitmap(square, SIZE, SIZE, true)
        f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }
}
