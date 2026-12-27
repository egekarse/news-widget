package com.ege.newswidget

import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress

/** The whole round against stand-ins for the outlets, Google's storage and FCM. */
class CheckerTest {
    private val feeds = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val pushes = java.util.concurrent.CopyOnWriteArrayList<JSONObject>()
    private val asked = java.util.concurrent.ConcurrentHashMap<String, MutableList<String?>>()
    @Volatile private var saved: String? = null
    @Volatile private var generation = 0L
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            val path = x.requestURI.path; val body = x.requestBody.readAllBytes().decodeToString()
            var code = 200; var out = ""
            when {
                path.startsWith("/feed/") -> {
                    val xml = feeds[path.removePrefix("/feed/")].orEmpty(); val tag = "\"${xml.hashCode()}\""
                    asked.getOrPut(path) { mutableListOf() } += x.requestHeaders.getFirst("If-None-Match")
                    x.responseHeaders.add("ETag", tag)
                    if (x.requestHeaders.getFirst("If-None-Match") == tag) code = 304 else out = xml
                    if (xml.isEmpty()) code = 503
                }
                path.endsWith("/token") -> out = """{"access_token":"t","expires_in":3600}"""
                path.startsWith("/upload/") -> if (x.requestURI.query.endsWith("ifGenerationMatch=$generation")) {
                    saved = body; generation++; out = """{"generation":"$generation"}"""
                } else code = 412
                path.startsWith("/storage/") -> if (saved == null) code = 404 else { x.responseHeaders.add("x-goog-generation", "$generation"); out = saved!! }
                path.endsWith("messages:send") -> { assertEquals("Bearer t", x.requestHeaders.getFirst("Authorization")); pushes += JSONObject(body); out = "{}" }
                else -> code = 404
            }
            val bytes = out.toByteArray()
            x.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) x.responseBody.write(bytes); x.close()
        }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"
    @After fun stop() = server.stop(0)

    private val start = java.time.Instant.parse("2026-12-24T09:00:00Z").toEpochMilli()
    private fun feed(vararg items: Pair<String, Int>) = "<rss><channel>" + items.joinToString("") { (t, m) ->
        "<item><title>$t</title><link>https://x.example/${t.hashCode()}</link><pubDate>${java.time.Instant.ofEpochMilli(start + m * 60_000L)}</pubDate></item>" } + "</channel></rss>"
    private fun checker(mode: Mode, revision: String = ""): Checker {
        val google = Google("p", { base }, base)
        return Checker(Region.TURKIYE, mode, false, Store(google, "b", Region.TURKIYE, revision), Push(google, false),
            Sources(Source("Google", "$base/feed/top"), listOf("NTV", "Sabah", "Karar").map { Source(it, "$base/feed/$it") }))
    }
    private fun quiet() { for (n in listOf("top", "NTV", "Sabah", "Karar")) feeds[n] = feed("Sıradan bir haber $n" to -10) }
    private fun quake() { feeds["NTV"] = feed("Marmara'da 6,2 büyüklüğünde deprem" to 1); feeds["Sabah"] = feed("Marmara'da 6,2 büyüklüğünde deprem oldu" to 1) }

    @Test fun `sends a new story once, and only in send mode`() {
        quiet(); val c = checker(Mode.SEND)
        assertEquals(0, c.check(start).getInt("sent"))
        quake()
        assertEquals(2, c.check(start + 120_000).getInt("sent"))
        assertEquals(setOf("son-dakika_TURKIYE_HIGH", "son-dakika_TURKIYE_NORMAL"), pushes.map { it.getJSONObject("message").getString("topic") }.toSet())
        assertEquals(0, c.check(start + 180_000).getInt("sent"))
        // A restarted server remembers.
        assertEquals(0, checker(Mode.SEND).check(start + 240_000).getInt("sent"))
        assertEquals(2, pushes.size)
        assertNotNull("unchanged feeds are asked with their ETag", asked["/feed/Karar"]!!.last { it != null })
    }

    @Test fun `listening chooses but sends nothing`() {
        quiet(); val c = checker(Mode.LISTEN); c.check(start); quake()
        val r = c.check(start + 120_000)
        assertEquals(2, r.getInt("chosen")); assertEquals(0, r.getInt("sent")); assertTrue(pushes.isEmpty())
    }

    @Test fun `what was already out when the server first starts is not news`() {
        quiet(); quake()
        assertEquals(0, checker(Mode.SEND).check(start + 120_000).getInt("chosen")); assertTrue(pushes.isEmpty())
    }

    @Test fun `a new version doesn't tell old stories late`() {
        // The list the version before left behind, in its format.
        saved = "[]"; generation = 1; quiet(); quake()
        val c = checker(Mode.SEND, "2")
        val r = c.check(start + 40 * 60_000)
        assertEquals(0, r.getInt("sent")); assertEquals(2, r.getInt("late")); assertTrue(pushes.isEmpty())
        // Neither in the next round nor after a restart, and new stories go out as usual.
        assertEquals(0, checker(Mode.SEND, "2").check(start + 42 * 60_000).getInt("sent"))
        feeds["NTV"] = feed("İzmir'de 6,6 büyüklüğünde deprem" to 43); feeds["Sabah"] = feed("İzmir'de 6,6 büyüklüğünde deprem oldu" to 43)
        assertEquals(2, checker(Mode.SEND, "2").check(start + 44 * 60_000).getInt("sent"))
        // A story that breaks while a version is being installed still goes out.
        feeds["NTV"] = feed("Van'da 6,1 büyüklüğünde deprem" to 50); feeds["Sabah"] = feed("Van'da 6,1 büyüklüğünde deprem oldu" to 50)
        assertEquals(2, checker(Mode.SEND, "3").check(start + 52 * 60_000).getInt("sent"))
    }

    @Test fun `two copies never send the same story`() {
        quiet(); val a = checker(Mode.SEND); a.check(start); val b = checker(Mode.SEND); b.check(start + 60_000)
        quake()
        assertEquals(2, a.check(start + 120_000).getInt("sent"))
        assertTrue(b.check(start + 121_000).has("skipped"))
        assertEquals(0, b.check(start + 181_000).getInt("sent"))
        assertEquals(2, pushes.size)
    }

    @Test fun `a feed that is down doesn't stop the round`() {
        quiet(); val c = checker(Mode.SEND); feeds["Karar"] = ""; c.check(start); quake()
        assertEquals(2, c.check(start + 120_000).getInt("sent"))
    }

    @Test fun `says why the feeds failed, and learns nothing from silence`() {
        for (n in listOf("top", "NTV", "Sabah", "Karar")) feeds[n] = ""
        val c = checker(Mode.LISTEN)
        assertEquals("no news", c.check(start).getString("skipped")); assertNull(saved)
        val sources = Sources(Source("Google", "$base/feed/top"), listOf(Source("NTV", "http://127.0.0.1:1/")))
        val line = Checker.problem(sources.refresh(start), sources.failed, true)!!
        assertEquals("ERROR", line.getString("severity"))
        for (part in listOf("Hiçbir kaynaktan", "HTTP 503 ×1 (Google)", "ConnectException ×1 (NTV)")) assertTrue(line.getString("message"), part in line.getString("message"))
        // The first round with news is still the first one.
        quiet(); quake()
        assertEquals(0, c.check(start + 120_000).getInt("chosen")); assertEquals(1L, generation)
    }

    @Test fun `öne çıkan and a category's story go out once, to their own topics, and are remembered`() {
        val six = listOf("NTV", "Sabah", "Karar", "Diken", "T24", "DHA")
        fun desk(): Checker {
            val google = Google("p", { base }, base)
            return Checker(Region.TURKIYE, Mode.SEND, false, Store(google, "b", Region.TURKIYE), Push(google, false),
                Sources(Source("Google", "$base/feed/top"), six.map { Source(it, "$base/feed/$it") },
                    subjects = mapOf("TECHNOLOGY" to Source("Google TECHNOLOGY", "$base/feed/teknoloji", every = Sources.SUBJECT_EVERY))), Desk(Region.TURKIYE))
        }
        val two = start + 2 * 60 * 60_000 // 14:00, away from the digests.
        feeds["top"] = feed("Sıradan bir haber" to -10); feeds["teknoloji"] = feed("Sıradan bir yazılım haberi" to -10)
        six.forEachIndexed { i, n -> feeds[n] = feed("Boğaz'da tarihi yalının restorasyonu tamamlandı ${"abcdef"[i]}" to 110) }
        val c = desk(); c.check(two)
        assertEquals(1, c.check(two + 5 * 60_000).getInt("sent"))
        fun topics() = pushes.map { it.getJSONObject("message").getString("topic") }
        fun last() = PushStory.parse(pushes.last().getJSONObject("message").getJSONObject("data").toMap().mapValues { it.value.toString() })!!
        assertEquals(listOf("one-cikan_TURKIYE"), topics())
        assertEquals(PushKind.HIGHLIGHT, last().kind); assertEquals(6, last().fresh)
        // Three outlets are enough for Teknoloji. Within 90 minutes of an Öne çıkan it goes to Teknoloji's readers only.
        pushes.clear()
        feeds["teknoloji"] = feed("Yeni katlanabilir telefon modeli tanıtıldı" to 145)
        for ((i, n) in listOf("NTV", "Sabah", "Karar").withIndex()) feeds[n] = feed("Yeni katlanabilir telefon modeli tanıtıldı ${"abc"[i]}" to 145)
        val d = desk(); for (i in 0..5) d.check(two + (30 + i * 5) * 60_000)
        assertEquals(listOf("kategori_TURKIYE_TECHNOLOGY"), topics()); assertEquals("TECHNOLOGY", last().subject)
        // Neither again: not two hours later, not after a restart. (Öne çıkan may still tell Teknoloji's story to everyone.)
        val e = desk(); for (i in 0..5) e.check(two + (150 + i * 5) * 60_000)
        assertEquals(1, topics().count { it.startsWith("kategori") })
        assertTrue(pushes.none { "yalının" in it.toString() })
    }

    /** The way Cloud Run calls it. From 24 to 26 December every feed timed out here, while direct calls to check() worked. */
    @Test fun `reads the feeds when called over HTTP`() {
        // This one runs on the real clock, and old stories are left out.
        val recent = ((System.currentTimeMillis() - start) / 60_000).toInt() - 10
        for (n in listOf("top", "NTV", "Sabah", "Karar")) feeds[n] = feed("Sıradan bir haber $n" to recent)
        val http = serve(checker(Mode.LISTEN), 0)
        try {
            val r = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI("http://127.0.0.1:${http.address.port}/check"))
                .POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build(), java.net.http.HttpResponse.BodyHandlers.ofString())
            assertEquals(r.body(), 3, JSONObject(r.body()).getInt("feeds"))
        } finally { http.stop(0) }
    }
}
