package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Headlines as Turkish outlets ran them on 27 December 2026, the morning of Ege's noon digest. */
class DigestMixTest {
    private val now = 1798362000000L  // 27 Dec 2026, 12:00 Istanbul
    private val hour = 3_600_000L
    private var n = 0
    private fun a(title: String, source: String, ago: Double) =
        Article(title, "https://ornek.example/${n++}", source, now - (ago * hour).toLong())

    private val pendik = listOf(
        a("Pendik'te 5 katlı binada korkutan patlama: İstanbul Valiliği'nden açıklama geldi", "Yeni Şafak", 2.0),
        a("Pendik'te iş yerinde patlama: 1'i ağır 4 yaralı", "BirGün", 2.2),
        a("Pendik'te binada patlama. Molozların altında kalan 4 kişi yaralandı", "NTV", 2.1),
        a("Pendik'te binada patlama: Yaralılar var", "Sözcü", 2.3),
    )
    private val muradiye = listOf(
        a("Van'da depremlerin merkez üssü Muradiye afet bölgesi ilan edildi", "Milliyet", 1.0),
        a("Van'ın Muradiye ilçesi afet bölgesi ilan edildi", "Sözcü", 1.1),
        a("Van'ın Muradiye ilçesi genel hayata etkili afet bölgesi ilan edildi", "T24", 1.2),
        a("Muradiye, afet bölgesi ilan edildi", "Sabah", 1.3),
    )
    private val damage = listOf(
        a("Van Muradiye'de hasar tespit çalışmaları tamamlandı", "NTV", 0.5),
        a("Van'ın Muradiye ilçesindeki depremlerin ardından hasar tespit çalışmaları tamamlandı", "Anadolu Ajansı", 0.6),
        a("Van'da hasar tespit çalışmaları tamamlandı", "TRT Haber", 0.7),
        a("Murat Kurum duyurdu: Van'daki depremlerin ardından hasar tespiti tamamlandı", "Cumhuriyet", 0.8),
    )
    private val others = listOf(
        a("Merkez Bankası faiz kararını açıkladı: Politika faizi yüzde 38'e indi", "NTV", 3.0),
        a("Merkez Bankası politika faizini yüzde 38'e indirdi", "Habertürk", 3.1),
        a("TBMM'de bütçe görüşmeleri tamamlandı", "Sözcü", 4.0),
        a("Meclis'te 2027 bütçesi kabul edildi", "T24", 4.1),
        a("Fenerbahçe deplasmanda Konyaspor'u 2-0 yendi", "NTV", 5.0),
        a("Galatasaray'dan transfer açıklaması", "Sabah", 5.0),
        // Another Van story the same day: a bus crash is not the earthquake.
        a("Van'da yolcu otobüsü devrildi: 12 yaralı", "Yeni Şafak", 6.0),
        a("Van'da yolcu otobüsü şarampole yuvarlandı", "Habertürk", 6.1),
    )

    @Test fun oneEventOneLineAndAMix() {
        val ranked = pendik + muradiye + damage + others
        val lines = Digest.choose(ranked, AppSettings(onboarded = true), now, digest = true).map { it.line }
        assertEquals(lines.toString(), 3, lines.size)
        assertEquals(lines.toString(), 1, lines.count { "Muradiye" in it || "hasar" in it })
        assertTrue(lines.toString(), lines.count(Digest::incident) <= 2)
        assertTrue(lines.toString(), lines.none(Digest::teaser))
    }

    @Test fun twoGroupsOfOneEventAreOne() {
        val spread = Digest.termSpread(pendik + muradiye + damage + others)
        fun entry(g: List<Article>) = Digest.Entry(g[0], g[0].title, g)
        assertTrue(Digest.sameEvent(entry(muradiye), entry(damage), spread))
        assertFalse(Digest.sameEvent(entry(damage), entry(others.takeLast(2)), spread))
        assertFalse(Digest.sameEvent(entry(pendik), entry(damage), spread))
    }

    @Test fun teasersGiveWayToTheNews() {
        assertTrue(Digest.teaser("Pendik'te 5 katlı binada korkutan patlama: İstanbul Valiliği'nden açıklama geldi"))
        assertTrue(Digest.teaser("Pendik'teki doğalgaz patlamasının güvenlik kamerası görüntüleri ortaya çıktı"))
        assertTrue(Digest.teaser("Antalya'da dereye düşen 10 yaşındaki Murat'tan acı haber"))
        assertFalse(Digest.teaser("Pendik'te iş yerinde patlama: 1'i ağır 4 yaralı"))
        assertFalse(Digest.teaser("Van'ın Muradiye ilçesi afet bölgesi ilan edildi"))
        val line = Digest.choose(pendik, AppSettings(onboarded = true), now, digest = true).single().line
        assertFalse(line, Digest.teaser(line))
    }

    @Test fun earthquakesCountAsDisasters() {
        assertTrue(Digest.incident("Van'da depremlerin merkez üssü Muradiye afet bölgesi ilan edildi"))
        assertTrue(Digest.incident("Van Muradiye'de hasar tespit çalışmaları tamamlandı"))
        assertFalse(Digest.incident("Meclis'te 2027 bütçesi kabul edildi"))
        assertFalse(Digest.incident("Seçim sonuçları açıklandı"))
    }
}
