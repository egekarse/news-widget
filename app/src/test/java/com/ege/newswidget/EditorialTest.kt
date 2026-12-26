package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class EditorialTest {
    private val now = 300_000_000L
    private fun story(title: String, id: String, age: Int = 0) = Article(title, id, id, now - age * 3600000L)
    private val policy = "Merkez Bankası politika faizini sabit tuttu"

    @Test fun coverageCanBeatGooglePosition() {
        val top = listOf(story("İzmir kıyılarında sergi açıldı", "a"), story(policy, "b"))
        assertEquals(policy, Gundem.rank(top, listOf(story(policy, "c")), now).first().title)
    }

    @Test fun oldFutureAndBaitDoNotLead() {
        val top = listOf(story("Bakın ne oldu!", "a"), story(policy, "b", 38), story(policy, "c", -2))
        assertTrue(Gundem.rank(top, emptyList(), now).isEmpty())
    }

    @Test fun duplicateLinksAndSourceAliasesDoNotManufactureCoverage() {
        val a = story(policy, "A")
        assertTrue(Gundem.rank(emptyList(), listOf(a, a, a.copy(link = "b", source = "A.com.tr")), now).isEmpty())
        assertEquals(2, Gundem.rank(emptyList(), listOf(a, story(policy, "b")), now).size)
    }

    @Test fun preferInformativeHeadlineForSameStory() {
        val bait = story("Merkez Bankası politika faizini sabit tuttu! İşte detaylar", "a")
        assertEquals(policy, Gundem.rank(listOf(bait), listOf(story(policy, "b")), now).first().title)
    }

    @Test fun onlyWholeSourceSentencesCanReplaceTitle() {
        val sentence = "Kurul önümüzdeki ay tekrar toplanacak."
        val text = "$policy. $sentence İşte detaylar için tıklayın. Son açıklamada uzmanlar..."
        assertEquals(listOf(sentence), Editorial.candidates(story(policy, "A"), text))
        assertTrue(Editorial.candidates(story(policy, "A"), "Başvurular yarın sabah saatlerinde yeniden").isEmpty())
    }

    @Test fun unrelatedPoliceOperationsAreSeparate() {
        val a = story("Yasa dışı bahis operasyonu: TFF yöneticisi Tahir Ediz Kıray gözaltında", "a")
        val b = story("Şanlıurfa merkezli 14 ilde yasa dışı bahis operasyonu: 91 şüpheli yakalandı", "b")
        val c = story("TFF yöneticisi Tahir Ediz Kıray gözaltına alındı", "c")
        assertFalse(Breaking.sameStory(a, b))
        assertTrue(Breaking.sameStory(a, c))
        assertEquals(2, Breaking.cluster(listOf(a, b, c)).size)
    }

    @Test fun onlyBuiltInPublicHosts() {
        assertTrue(Editorial.allowed("https://webrazzi.com/haber"))
        assertFalse(Editorial.allowed("https://webrazzi.com.example.org/haber"))
        assertFalse(Editorial.allowed("https://someone@webrazzi.com/haber"))
        assertFalse(Editorial.allowed("http://webrazzi.com/haber"))
        assertTrue(TRADE_FEEDS.keys.all { topicOf(it) != null })
        assertEquals(PRESET_TOPICS.map { it.id }.toSet() - setOf("TOP", LATEST, ForYou.ID, MINE_TOPIC), TRADE_FEEDS.keys)
        assertTrue(TRADE_FEEDS.values.all { it.isNotEmpty() && it.distinctBy(Publisher::url).size == it.size })
    }
}
