package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Ege's verdicts on the report of Dec 29, with headlines as the outlets ran them. */
class Dec29Test {
    private fun at(day: Int, clock: String) = LocalDateTime.of(2026, 12, day, clock.take(2).toInt(), clock.takeLast(2).toInt()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun news(day: Int, vararg list: Triple<String, String, String>) = list.map { (clock, source, title) ->
        Article(title = title, link = "https://ornek.example/$source/$clock", source = source, time = at(day, clock)) }.sortedByDescending { it.time }
    private fun entry(list: List<Article>) = Digest.Entry(list.first(), Breaking.cleanTitle(list.first().title), list)

    private val cards = news(28,
        Triple("21:45", "Odatv", "Bakan Çiftçi’den kimlik kartı uyarısı: 8,6 milyon kişinin kimliği geçerliliğini yitirecek"),
        Triple("22:08", "Anadolu Ajansı", "Bakan Çiftçi'den kimlik kartlarının geçerlilik süresine ilişkin uyarı"),
        Triple("22:16", "Sabah", "Bakan Çiftçi’den vatandaşlara kimlik kartı uyarısı!"),
        Triple("22:32", "Milliyet", "Kimlik kartı süreniz dolabilir! Bakan Çiftçi uyardı: Son günlere yaklaştık"),
        Triple("22:40", "CNN Türk", "Bakan Çiftçi'den kimlik kartı uyarısı: 8,6 milyon kişinin geçerlilik süresi sona eriyor"),
    )
    private fun alerts(list: List<Article>, now: Long) = Breaking.candidates(emptyList(), list, emptyList(), AppSettings(onboarded = true), now)

    @Test fun whatReachesMillionsNeedsFiveOutletsAndNoFrontPage() {
        assertEquals(1, alerts(cards, at(28, "22:45")).size)
        assertTrue(alerts(cards.drop(1), at(28, "22:45")).isEmpty())
        // The same five without the figure are an ordinary story.
        assertTrue(alerts(cards.map { it.copy(title = it.title.replace("8,6 milyon kişinin", "Kartların")) }, at(28, "22:45")).isEmpty())
    }

    @Test fun anAccidentWithOneHurtNeedsEightOutlets() {
        val tree = listOf("DHA", "NTV", "Karar", "Cumhuriyet", "İHA", "CNN Türk").mapIndexed { i, o -> Triple("13:0$i", o, "Kadıköy'de ağaç işçi konteynerlerinin üzerine devrildi: 1 yaralı") }
        assertTrue(Digest.weakIncident(entry(news(29, *tree.toTypedArray()))))
        assertFalse(Digest.weakIncident(entry(news(29, *(tree + Triple("13:10", "Sabah", "Ağaç devrildi: 1 yaralı") + Triple("13:11", "Hürriyet", "Ağaç devrildi: 1 yaralı")).toTypedArray()))))
        // Pendik, Dec 27: another headline counts more, so five outlets are enough.
        val pendik = listOf("DHA", "NTV", "Karar", "Sabah").mapIndexed { i, o -> Triple("08:0$i", o, "Pendik'te iş yerinde patlama: 1'i ağır 4 yaralı") } + Triple("08:05", "Sözcü", "İstanbul'da doğal gaz patlaması: Biri ağır iki yaralı")
        assertFalse(Digest.weakIncident(entry(news(27, *pendik.toTypedArray()))))
    }

    @Test fun aVisitorReceivedIsRoutineAndALawPassedIsNot() {
        fun one(title: String) = Digest.routine(entry(news(29, Triple("17:40", "Sabah", title))))
        assertTrue(one("Başkan Erdoğan DSP Genel Başkanı Aksakal'ı kabul etti"))
        assertTrue(one("Cumhurbaşkanı Erdoğan, AYM Başkanı İnce’yi kabul etti"))
        assertFalse(one("TBMM Genel Kurulu bütçe kanununu kabul etti"))
        assertFalse(one("Cumhurbaşkanı Erdoğan, Aliyev ile görüştü"))
    }

    @Test fun aPoliticalBodySetUpIsAnOutcome() {
        assertTrue(Gundem.publicOutcome("Barış ve Demokratik Toplum Koordinasyonu kuruldu: Abdullah Öcalan koordinatör olacak"))
        assertFalse(Gundem.publicOutcome("Van'da 618 konteyner ve 1497 çadır kuruldu"))
    }
}
