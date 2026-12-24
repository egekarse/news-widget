package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Headlines as Turkish outlets ran them on 23 and 24 December 2026. */
class DigestChoiceTest {
    private val now = 1798102800000L  // 24 Dec 2026, 12:00 Istanbul
    private val hour = 3_600_000L
    private fun a(title: String, source: String, ago: Double) =
        Article(title, "https://ornek.example/" + title.hashCode(), source, now - (ago * hour).toLong())

    @Test fun englishLineIsForeignInTurkish() {
        assertTrue(Gundem.foreign("Merdan Yanardağ has been released", "tr"))
        assertFalse(Gundem.foreign("Merdan Yanardağ tahliye edildi", "tr"))
        assertFalse(Gundem.foreign("MSB: S-400'den çıkma süreci başladı", "tr"))
        assertFalse(Gundem.foreign("Merdan Yanardağ has been released", "en"))
    }

    @Test fun teasersAreVague() {
        assertTrue(Gundem.vague("Yeni asgari ücret birçok ödemeyi değiştirecek: İşte 2027 tutarları"))
        assertTrue(Gundem.vague("İsa Karakaş asgari ücret zammı sonrası değişen 269 kalemi tek tek açıkladı"))
        assertTrue(Gundem.vague("Asgari ücrette kimsenin bilmediği 70 bin TL'lik detay: 3 destek devreye girdi"))
        assertFalse(Gundem.vague("Yeni asgari ücret belli oldu"))
        assertFalse(Gundem.vague("MSB'den S-400, F-35 ve CAATSA açıklaması"))
    }

    @Test fun digestHasThreeSubjectsInTurkish() {
        val ranked = listOf(
            a("Merdan Yanardağ has been released", "BirGün", 2.5),
            a("Merdan Yanardağ tahliye edildi", "Habertürk", 15.0),
            a("Gazeteci Merdan Yanardağ 14 ayın ardından tahliye edildi", "T24", 13.6),
            a("Yeni asgari ücret birçok ödemeyi değiştirecek: İşte 2027 tutarları", "BirGün", 2.2),
            a("Asgari ücretle değişti: İşsizlik maaşı, kıdem tazminatı, GSS primi", "Diken", 1.6),
            a("Asgari ücretle birlikte birçok ödeme kalemi değişti: İşte 2027'de yeni ödenekler", "Karar", 1.4),
            a("MSB: S-400'den çıkma süreci başladı", "NTV", 0.1),
            a("MSB'den S-400, F-35 ve CAATSA açıklaması", "Habertürk", 0.2),
            a("MSB açıkladı: S-400'lerin sahipliğinden çıkılma süreci başladı", "Sabah", 0.2),
            a("Hızlı tren hattında sefer sayısı artırılıyor", "Kent Postası", 1.0),
            a("Hızlı tren seferlerinin sayısı artırılıyor", "Günlük Bülten", 1.1),
        )
        val lines = Digest.choose(ranked, AppSettings(onboarded = true), now).map { it.line }
        assertEquals(3, lines.size)
        assertTrue(lines.none { Gundem.foreign(it, "tr") })
        assertTrue(lines.count { "asgari" in Breaking.norm(it) } <= 1)
        assertTrue(lines.none { Gundem.vague(it) })
    }

    @Test fun officialAnnouncementAlertsWithoutTheFrontPage() {
        val reports = listOf(
            a("SON DAKİKA | MSB açıkladı: S-400'lerin sahipliğinden çıkılma süreci başladı!", "Sabah", 0.02),
            a("MSB'den açıklama! S-400'lerde sahiplikten çıkış süreci başladı: ABD ile gemi görüşmesi sürüyor", "A Haber", 0.02),
            a("MSB’den S-400 açıklaması: S-400’lerin sahipliğinden çıkma sürecini başlattık", "Yeni Şafak", 0.0),
        )
        assertEquals(1, Breaking.candidates(emptyList(), reports, emptyList(), AppSettings(onboarded = true), now).size)
        assertTrue(AlertPriority.official("MSB'den S-400, F-35 ve CAATSA açıklaması"))
        assertFalse(AlertPriority.official("MSB: Son bir haftada 23 terörist etkisiz hale getirildi"))
        val two = reports.take(2)
        assertTrue(Breaking.candidates(emptyList(), two, emptyList(), AppSettings(onboarded = true), now).isEmpty())
    }

    @Test fun digestCarriesWhatAnAlertSentButNotWhatAnEarlierDigestSaid() {
        val bus = listOf(
            a("Van'da yolcu otobüsü buzlanan yolda devrildi: 1'i ağır 12 yaralı", "Yeni Şafak", 1.0),
            a("Van'da yolcu otobüsü devrildi: 13 kişi yaralandı", "NTV", 1.1),
        )
        val other = listOf(a("Hızlı tren hattında sefer sayısı artırılıyor", "Kent Postası", 1.0),
            a("Hızlı tren seferlerinin sayısı artırılıyor", "Günlük Bülten", 1.1))
        val alerted = AppSettings(onboarded = true, notified = bus.flatMap(Breaking::alertKeys))
        // Son dakika sent the bus crash: the digest still carries it, Öne çıkanlar' picker does not.
        assertTrue(Digest.choose(bus + other, alerted, now, digest = true).any { "otobüs" in it.line })
        assertTrue(Digest.choose(bus + other, alerted, now).none { "otobüs" in it.line })
        // The noon digest carried it: 21:00 doesn't repeat it, but a new headline in the story can come back.
        val noon = AppSettings(onboarded = true, digestSeen = bus.flatMap(Breaking::alertKeys))
        val evening = now + 9 * hour
        assertTrue(Digest.choose(bus + other, noon, evening - 8 * hour, digest = true).none { "otobüs" in it.line })
        val update = a("Van'daki otobüs kazasında ölü sayısı 3'e yükseldi, sürücü gözaltına alındı", "Habertürk", -8.5)
        val update2 = a("Van otobüs kazası: hayatını kaybedenlerin sayısı 3 oldu", "Sözcü", -8.6)
        val lines = Digest.choose(bus + update + update2 + other, noon, evening, digest = true).map { it.line }
        assertTrue(lines.toString(), lines.none { it.startsWith("Van'da yolcu otobüsü buzlanan") })
    }
}
