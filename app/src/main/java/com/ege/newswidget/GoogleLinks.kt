package com.ege.newswidget

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Google News links don't lead straight to the outlet; they open a Google page first.
 * This finds the outlet's own address, so the reader can load the real article.
 */
object GoogleLinks {
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36"
    private val cache = ConcurrentHashMap<String, String>()

    fun isGoogle(link: String) = link.contains("news.google.com")

    /** The outlet's address for a Google News link, or null if it can't be found. Call off the main thread. */
    fun decode(link: String): String? {
        if (!isGoogle(link)) return link
        cache[link]?.let { return it }
        val id = Regex("/articles/([^?/]+)").find(link)?.groupValues?.get(1) ?: return null
        val url = oldStyle(id) ?: runCatching { newStyle(id) }.getOrNull() ?: return null
        cache[link] = url
        return url
    }

    /** Older links carry the address inside the id itself. */
    private fun oldStyle(id: String): String? = runCatching {
        val bytes = Base64.decode(id.padEnd((id.length + 3) / 4 * 4, '='), Base64.URL_SAFE)
        val s = String(bytes, Charsets.ISO_8859_1)
        if (s.contains("AU_yqL")) null else Regex("https?://[\\x21-\\x7e]+").find(s)?.value
    }.getOrNull()

    /** Newer links: Google's own page gives a signature, and Google's service returns the address. */
    private fun newStyle(id: String): String? {
        val page = Jsoup.connect("https://news.google.com/rss/articles/$id").userAgent(UA).timeout(15_000).get()
        val div = page.selectFirst("[data-n-a-sg][data-n-a-ts]") ?: return null
        val sg = div.attr("data-n-a-sg")
        val ts = div.attr("data-n-a-ts")
        val inner = "[\"garturlreq\",[[\"X\",\"X\",[\"X\",\"X\"],null,null,1,1,\"US:en\",null,1,null,null,null,null,null,0,1]," +
            "\"X\",\"X\",1,[1,1,1],1,1,null,0,0,null,0],\"$id\",$ts,\"$sg\"]"
        val freq = "[[[\"Fbv4je\"," + JSONObject.quote(inner) + ",null,\"generic\"]]]"
        val c = URL("https://news.google.com/_/DotsSplashUi/data/batchexecute").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
        c.setRequestProperty("User-Agent", UA)
        val body = try {
            c.outputStream.use { it.write(("f.req=" + URLEncoder.encode(freq, "UTF-8")).toByteArray()) }
            c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
        val json = body.substringAfter("\n\n", body.substringAfter(")]}'"))
        runCatching {
            val arr = JSONArray(json.trim())
            val payload = arr.getJSONArray(0).getString(2)
            return JSONArray(payload).getString(1)
        }
        return Regex("garturlres\\\\\",\\\\\"(https?://[^\\\\\"]+)").find(body)?.groupValues?.get(1)
    }
}
