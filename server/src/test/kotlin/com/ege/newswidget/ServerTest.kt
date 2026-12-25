package com.ege.newswidget

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ServerTest {
    // 24 Dec 2026, 12:00 in Istanbul.
    private val noon = java.time.Instant.parse("2026-12-24T09:00:00Z").toEpochMilli()
    private fun at(title: String, source: String, minute: Int, second: Int = 0) =
        Article(title, "https://$source.example/${title.hashCode()}", source, noon + minute * 60_000L + second * 1000L)

    // The day Bundle was first, with the times the outlets' own feeds gave.
    private val s400 = listOf(
        at("SON DAKİKA | MSB açıkladı: S-400'lerin sahipliğinden çıkılma süreci başladı! F-35 tedariği süreci nasıl işleyecek?", "Sabah", -1, 6),
        at("MSB'den açıklama! S-400'lerde sahiplikten çıkış süreci başladı: ABD ile gemi görüşmesi sürüyor", "A Haber", -1, 20),
        at("MSB’den S-400 açıklaması: S-400’lerin sahipliğinden çıkma sürecini başlattık", "Yeni Şafak", 0, 38),
        at("MSB: S-400'den çıkma süreci başladı", "NTV", 17, 40),
    )

    private fun play(engine: Engine, all: List<Article>, from: Int, to: Int, top: List<Article> = emptyList()) =
        (from..to).flatMap { m -> val now = noon + m * 60_000L; engine.decide(top, all.filter { it.time <= now }, now).map { m to it } }

    @Test fun `fast rule finds the S-400 story within two minutes and tells it once`() {
        val told = play(Engine(Region.TURKIYE, withFast = true), s400, -3, 40)
        assertEquals(1, told.first { it.second.level == Sensitivity.NORMAL }.first)
        assertEquals("once for each frequency", told.size, told.map { it.second.level }.distinct().size)
        assertEquals("MSB’den S-400 açıklaması: S-400’lerin sahipliğinden çıkma sürecini başlattık", told.first().second.story.line)
    }

    @Test fun `without the fast rule the same speed is not enough`() {
        val sudden = listOf(at("SON DAKİKA | Kuzey Kıbrıs'ta hükümet ortakları koalisyondan çekildi", "Sabah", 0), at("Kuzey Kıbrıs'ta koalisyon ortakları hükümetten çekildi", "NTV", 2),
            at("Kuzey Kıbrıs'ta hükümet ortakları çekildi, koalisyon bitti", "Karar", 3))
        val fast = play(Engine(Region.TURKIYE, withFast = true), sudden, 0, 40)
        assertTrue(fast.isNotEmpty() && fast.all { it.second.fast && it.first == 3 })
        assertTrue(play(Engine(Region.TURKIYE, withFast = false), sudden, 0, 40).isEmpty())
    }

    @Test fun `routine stories without a breaking label or spread over an hour stay out of the fast rule`() {
        val posts = listOf("Haber7" to 10, "A Haber" to 11, "NTV" to 16, "Sabah" to 39)
            .map { (s, m) -> at("Hazine ve Maliye Bakanlığı'nda üst düzey atamalar $s", s, m) }
        assertTrue(play(Engine(Region.TURKIYE, true), posts, 0, 60).isEmpty())
        val slow = listOf(at("SON DAKİKA | Van'da yolcu otobüsü devrildi", "Sabah", 0), at("Van'da yolcu otobüsü devrildi: yaralılar var", "NTV", 20),
            at("Yolcu otobüsü Van'da devrildi", "Karar", 40))
        assertTrue(play(Engine(Region.TURKIYE, true), slow, 0, 60).none { it.second.fast })
    }

    private val quake = listOf("NTV", "Sabah", "Sözcü").mapIndexed { i, s -> at("Marmara Denizi'nde 6,2 büyüklüğünde deprem ${"!".repeat(i)}", s, i) }

    @Test fun `a big quake goes to frequent and normal phones by the app's own rule`() {
        val told = play(Engine(Region.TURKIYE, false), quake, 0, 30)
        assertEquals(setOf(Sensitivity.HIGH, Sensitivity.NORMAL), told.map { it.second.level }.toSet())
        assertEquals(2, told.size)
        assertEquals("disaster", told.first().second.story.category)
    }

    @Test fun `night alerts carry the night condition and day alerts a plain topic`() {
        val shift = 14 * Source.HOUR // 02:00
        val engine = Engine(Region.TURKIYE, false)
        val now = noon + shift + 3 * 60_000L
        val d = engine.decide(emptyList(), quake.map { it.copy(time = it.time + shift) }, now).first { it.level == Sensitivity.NORMAL }
        assertTrue(d.night)
        assertEquals("'son-dakika_TURKIYE_NORMAL' in topics && 'gece-acik' in topics", Push.message(d).getString("condition"))
        val day = play(Engine(Region.TURKIYE, false), quake, 0, 5).first { it.second.level == Sensitivity.NORMAL }.second
        val m = Push.message(day)
        assertEquals("son-dakika_TURKIYE_NORMAL", m.getString("topic"))
        assertFalse(m.has("notification"))
        assertEquals("HIGH", m.getJSONObject("android").getString("priority"))
    }

    @Test fun `an iPhone message is visible, fits and goes to the frequency, limit and night of its readers`() {
        val d = play(Engine(Region.TURKIYE, false), quake, 0, 5).first { it.second.level == Sensitivity.NORMAL }.second
        assertEquals(1, d.inHour)
        val m = ApplePush.message(d)!!
        assertEquals(listOf(1, 2, 3, 5, 10).joinToString(" || ") { "'ios_son-dakika_TURKIYE_NORMAL_$it' in topics" }, m.getString("condition"))
        assertFalse("iPhones only", m.has("android") || m.has("notification"))
        val aps = m.getJSONObject("apns").getJSONObject("payload").getJSONObject("aps")
        assertEquals("alert.breaking", aps.getJSONObject("alert").getString("title-loc-key"))
        assertEquals(d.story.line, aps.getJSONObject("alert").getString("body"))
        assertEquals(1, aps.getInt("mutable-content"))
        assertEquals((d.story.sentAt / 1000 + 1800).toString(), m.getJSONObject("apns").getJSONObject("headers").getString("apns-expiration"))
        assertNotNull(PushStory.parse(m.getJSONObject("data").toMap().mapValues { it.value.toString() }))

        val night = Decision(d.level, d.story, d.group, true, false, false, 4)
        assertEquals("'ios_gece_TURKIYE_NORMAL_5' in topics || 'ios_gece_TURKIYE_NORMAL_10' in topics", ApplePush.message(night)!!.getString("condition"))
        assertEquals("ios_son-dakika_TURKIYE_NORMAL_10", ApplePush.message(Decision(d.level, d.story, d.group, false, false, false, 6))!!.getString("topic"))
        assertNull(ApplePush.message(Decision(d.level, d.story, d.group, false, false, false, 11)))
    }

    @Test fun `the visible part of an iPhone message takes its room from the headlines`() {
        val many = (1..12).map { at("Meclis'te kabul edildi: uzun bir başlık örneği, çok sayıda Türkçe harf ığüşöç ve biraz daha sözcük taşıyan satır $it", "Kaynak $it", it) }
        val story = PushStory("a-1", Region.TURKIYE, "politics", noon, 12, true, many[0].title, many)
        val m = ApplePush.message(Decision(Sensitivity.HIGH, story, many, false, false, false, 1))!!
        val data = m.getJSONObject("data").toMap().mapValues { it.value.toString() }
        val aps = m.getJSONObject("apns").getJSONObject("payload").getJSONObject("aps").toString().toByteArray().size
        assertTrue("${PushStory.size(data)} + $aps", PushStory.size(data) + aps <= PushStory.LIMIT)
        val back = PushStory.parse(data)!!
        assertTrue("${back.articles.size}", back.articles.size in 3..10)
        assertEquals(many[0], back.articles[0])
        assertEquals(12, back.outlets)
    }

    @Test fun `each story of an hour counts for its own frequency`() {
        val engine = Engine(Region.TURKIYE, false)
        engine.told += Told("x", noon, linkedSetOf("konu"), linkedSetOf("k"), mutableMapOf(Sensitivity.NORMAL to noon, Sensitivity.HIGH to noon - 2 * Source.HOUR))
        val told = engine.decide(emptyList(), quake, noon + 5 * 60_000L).associate { it.level to it.inHour }
        assertEquals(mapOf(Sensitivity.HIGH to 1, Sensitivity.NORMAL to 2), told)
    }

    @Test fun `memory survives a restart`() {
        val first = Engine(Region.TURKIYE, true)
        play(first, s400, -3, 5)
        val restored = first.told.map { Told.of(JSONObject(it.json().toString())) }.toMutableList()
        assertTrue(play(Engine(Region.TURKIYE, true, restored), s400, 6, 40).isEmpty())
    }

    @Test fun `the brake holds back a flood but never a disaster`() {
        val engine = Engine(Region.TURKIYE, false)
        repeat(Engine.PER_HOUR) { engine.told += Told("x$it", noon, linkedSetOf("konu $it"), linkedSetOf("k$it"), mutableMapOf(Sensitivity.NORMAL to noon)) }
        val d = engine.decide(emptyList(), quake, noon + 5 * 60_000L).first { it.level == Sensitivity.NORMAL }
        assertFalse(d.held)
    }

    @Test fun `a message fits FCM's topic limit and reads back the same`() {
        val many = (1..12).map { at("Meclis'te kabul edildi: uzun bir başlık örneği, çok sayıda Türkçe harf ığüşöç ve biraz daha sözcük taşıyan satır $it", "Kaynak $it", it) }
        val story = PushStory("a-1", Region.TURKIYE, "politics", noon, 12, true, many[0].title, many)
        val data = story.data()
        assertTrue("${PushStory.size(data)}", PushStory.size(data) <= PushStory.LIMIT)
        val back = PushStory.parse(data)!!
        assertTrue(back.articles.size in 5..11)
        assertEquals(many.take(back.articles.size), back.articles)
        assertEquals(12, back.outlets)
        assertNull(PushStory.parse(data + ("a" to "Başlık\thttp://example.com\tX\t1")))
        assertNull(PushStory.parse(data + ("v" to "2")))
    }

    @Test fun `feeds are read like the app reads them`() {
        val rss = """<?xml version="1.0"?><rss><channel><item><title><![CDATA[SON DAKİKA | Deneme  haberi]]></title><link>https://a.com/1</link>
            <pubDate>Thu, 24 Dec 2026 11:59:06 +0300</pubDate><description><![CDATA[<p>Özet &amp; metin.</p>]]></description></item></channel></rss>"""
        val a = Rss.parse(rss, google = false, limit = 10).single()
        assertEquals("SON DAKİKA | Deneme haberi", a.title)
        assertEquals("2026-12-24T08:59:06Z", java.time.Instant.ofEpochMilli(a.time).toString())
        assertEquals("Özet & metin.", a.summary)
        assertEquals("https://b.com/2", Rss.parse("""<rss xmlns:atom="a"><channel><atom:link href="https://b.com/rss"/><item><title>Başlık</title>
            <atom:link href="https://b.com/2"/></item></channel></rss>""", false, 10).single().link)
        val g = Rss.parse("""<rss><channel><item><title>Haber - Son - NTV Haber</title><link>https://news.google.com/x</link>
            <pubDate>Thu, 24 Dec 2026 08:59:06 GMT</pubDate><source url="https://www.ntv.com.tr">NTV Haber</source></item></channel></rss>""", true, 10).single()
        assertEquals("Haber - Son", g.title); assertEquals("https://www.ntv.com.tr", g.site)
    }

    @Test fun `two outlets' odd clocks are put right`() {
        assertEquals("2026-12-24T09:28:33Z", java.time.Instant.ofEpochMilli(Rss.date("Thu, 24 Dec 2026 09:28:33 Z")).toString())
        assertEquals("2026-12-24T09:52:18Z", java.time.Instant.ofEpochMilli(Rss.date("Thu, 24 Dec 2026 09:52:18  Z")).toString())
        // 12:37 in Istanbul, labelled 12:37 GMT.
        val cnn = listOf(at("a", "CNN Türk", 180 + 37), at("b", "CNN Türk", 180 + 20))
        assertEquals(listOf(noon + 37 * 60_000L, noon + 20 * 60_000L), Rss.corrected(cnn, noon + 60 * 60_000L).map { it.time })
        val right = listOf(at("a", "NTV", 59))
        assertEquals(right, Rss.corrected(right, noon + 60 * 60_000L))
    }

    @Test fun `a failing feed is asked less and less often`() {
        val s = Source("x", "https://x.example/rss")
        val waits = (1..7).map { s.failed(0, 500, 0); (s.next + 5_000) / 60_000 }
        assertEquals(listOf(1L, 2L, 4L, 8L, 16L, 30L, 30L), waits)
        s.failed(0, 429, 3 * Source.HOUR); assertEquals(3 * Source.HOUR - 5_000, s.next)
        s.failed(0, 403, 0); assertEquals(Source.HOUR - 5_000, s.next)
        s.succeeded(0, 120_000); assertEquals(115_000, s.next)
        s.succeeded(0, 86_400_000); assertEquals(295_000, s.next)
    }

    @Test fun `only known outlets are asked`() = assertEquals(PUBLISHERS.getValue(Region.TURKIYE).size, Sources(Region.TURKIYE).outlets.size)
}
