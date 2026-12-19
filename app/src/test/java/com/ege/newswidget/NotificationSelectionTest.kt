package com.ege.newswidget

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NotificationSelectionTest {
    private val now = 300_000_000L
    private fun story(title: String, id: String) = Article(title, id, id, now)
    private val specific = story("Bahçeli: MHP 15. Olağan Büyük Kongresi 7 Şubat'ta yapılacak", "ntv")
    private val vague = story("MHP'de kurultay tarihi belli oldu", "karar")
    private val error = "Metin bulunmadığı için haber oluşturulamıyor."
    private val policy = story("Merkez Bankası politika faizini sabit tuttu", "bank")

    @Test fun sameAnnouncementFromTwoSourcesKeepsTheDate() = runBlocking {
        val group = Breaking.cluster(listOf(vague, specific)).single()
        assertEquals(specific to specific.title, Breaking.alertLine(group, Region.TURKIYE))
        val picked = Digest.choose(group, AppSettings(), now).single()
        assertEquals(specific, picked.article)
        assertEquals(specific.title, picked.line)
        assertEquals(2, picked.related.size)
    }

    @Test fun differentPartyOrNewDevelopmentStillGetsThrough() {
        assertFalse(Breaking.sameStory(specific, vague.copy(title = "CHP’de kurultay tarihi belli oldu")))
        assertFalse(Breaking.sameStory(specific, specific.copy(title = "MHP 15. Olağan Büyük Kongresi ertelendi")))
        assertFalse(Breaking.sameStory(specific, specific.copy(title = specific.title.replace("7 Şubat", "3 Mart"))))
        assertFalse(Breaking.sameStory(vague, story("Sınav tarihi belli oldu", "other")))
    }

    @Test fun reuseHistoryInBothDirectionsAndAcrossOutlets() {
        for (s in listOf(AppSettings(notified = Breaking.alertKeys(vague)),
            AppSettings(digestSeen = Breaking.alertKeys(vague)))) {
            assertTrue(Breaking.recentStories(s).any { Breaking.sameStory(it, Breaking.words(specific.title)) })
            assertTrue(Digest.choose(listOf(specific), s, now).isEmpty())
        }
    }

    @Test fun unusableLinesNeverDisplaceActualNews() {
        val unavailable = story(error, "missing")
        val empty = vague.copy(summary = error)
        val one = story("İzmir kıyılarında yeni bir sergi açıldı", "sergi")
        val two = story("Yeni tren hattı yarın hizmete giriyor", "tren")
        val ranked = listOf(unavailable, empty, one, two, policy, policy.copy(source = "bbc", link = "copy"))
        val lines = Digest.choose(ranked, AppSettings(), now).map { it.line }
        assertEquals(listOf(policy.title, one.title, two.title), lines)
        assertTrue(Digest.choose(listOf(unavailable, empty), AppSettings(), now).isEmpty())
        assertFalse(Breaking.usableLine("No article text provided."))
    }

    @Test fun broadConsequencesBeatAnecdotesAndMeetingRecaps() {
        val anecdote = "Küçük çocuk zirvede gördü, Cumhurbaşkanı Erdoğan'dan istedi"
        val meeting = "Belediye başkanı dün yaptığı toplantının detaylarını paylaştı"
        val closure = "İran, Hürmüz Boğazı’nı gemi trafiğine kapattı"
        val rule = "Ticari araçlarda kamera zorunluluğu ertelendi"
        val arrest = "Lider Camgöz Arjantin'de yakalandı"
        fun copies(title: String, n: Int) = List(n) { story(title, "$title-$it") }
        val ranked = copies(anecdote, 3) + copies(meeting, 3) + copies(arrest, 6) +
            copies(closure, 3) + copies(rule, 5)
        assertFalse(Breaking.usableLine(anecdote))
        assertFalse(Breaking.usableLine(meeting))
        assertEquals(listOf(rule, closure, arrest), Digest.choose(ranked, AppSettings(), now).map { it.line })
    }

    @Test fun fullSourceSentenceMayReplaceTeaserAndMustRespectUserFilters() {
        val fact = "MHP kongresi 7 Şubat tarihinde yapılacak."
        val item = vague.copy(summary = fact)
        val items = listOf(item, policy.copy(time = now - 25 * 3600000L))
        assertEquals(fact, Digest.choose(items, AppSettings(), now).single().line)
        assertTrue(Digest.choose(items, AppSettings(mutedWords = listOf("şubat")), now).isEmpty())
        assertTrue(Digest.choose(items, AppSettings(muted = listOf("karar")), now).isEmpty())
    }
}
