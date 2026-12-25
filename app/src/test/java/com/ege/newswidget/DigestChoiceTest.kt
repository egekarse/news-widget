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

    @Test fun aRegulatorsDecisionForThePublicAlerts() {
        // 24 December 2026, 21:44 to 21:59, with the outlets' own links: Bundle sent it at 22:20.
        fun r(title: String, source: String, link: String, ago: Double) = Article(title, link, source, now - (ago * hour).toLong())
        val reports = listOf(
            r("BDDK'dan kredi kartı limitlerine yeni düzenleme", "Bloomberg HT",
                "https://www.bloomberght.com/bddk-dan-kredi-karti-limitlerine-yeni-duzenleme-3798793", 0.02),
            r("BDDK, kredi kartlarının kullanılmayan limitlerinin azaltılmasına ilişkin hükümleri yürürlükten kaldırdı", "Anadolu Ajansı",
                "https://www.aa.com.tr/tr/ekonomi/bddk-kredi-kartlarinin-kullanilmayan-limitlerinin-azaltilmasina-iliskin-hukumleri-yururlukten-kaldirdi/4170374", 0.08),
            r("BDDK’dan kredi kartı limitlerine ilişkin yeni karar: Limit düşürme uygulaması kaldırıldı", "Karar",
                "https://www.karar.com/ekonomi-haberleri/bddkdan-kredi-karti-limitlerine-iliskin-yeni-karar-limit-dusurme-2092380", 0.22),
            r("Kredi kartı limitlerinde yeni dönem", "Habertürk",
                "https://www.haberturk.com/ekonomi/bddk-kredi-karti-limitlerinin-gelirle-uyumlu-hale-getirilmesi-icin-bankalara-sure-verdi-3937649", 0.27),
        )
        assertEquals(1, Breaking.candidates(emptyList(), reports, emptyList(), AppSettings(onboarded = true), now).size)
        // The line says what BDDK did, not "yeni düzenleme".
        val story = Breaking.candidates(emptyList(), reports, emptyList(), AppSettings(onboarded = true), now).single()
        assertEquals("BDDK, kredi kartlarının kullanılmayan limitlerinin azaltılmasına ilişkin hükümleri yürürlükten kaldırdı",
            kotlinx.coroutines.runBlocking { Breaking.alertLine(story, Region.TURKIYE) }?.second)
        assertFalse(AlertPriority.regulation("Kredi kartı limitleri düşecek mi? BDDK yeni kararını açıkladı"))
        assertFalse(AlertPriority.regulation("Hazine ve Maliye Bakanlığı vergi düzenlemesi için çalışma başlattı"))
        assertFalse(AlertPriority.regulation("AKP’li Savcı Sayan’dan Hazine ve Maliye Bakanlığı’na: ‘BDDK Başkanı Şahap Kavcıoğlu’nu kim koruyor?’"))
        assertTrue(AlertPriority.regulation("BDDK'dan kredi kartı limitlerine yeni düzenleme"))
        assertTrue(Breaking.candidates(emptyList(), reports.takeLast(2), emptyList(), AppSettings(onboarded = true), now).isEmpty())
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

    @Test fun atMostOneAccidentOrCrimeAmongTheThree() {
        // The 24 Dec 15:29 feeds: three accident stories, each from three outlets, ahead of S-400.
        fun story(title: String, vararg sources: String) = sources.mapIndexed { i, s -> a(title.replace(":", if (i == 0) ":" else " -"), s, 0.5 + i * 0.1) }
        val ranked = story("11 kişinin öldüğü zincirleme kazada karar: İki otobüs şoförüne 7,5 yıl hapis", "Sabah", "NTV", "Habertürk") +
            story("Artvin'de iş cinayeti: Otel inşaatındaki iskele çöktü, 2 işçi hayatını kaybetti", "BirGün", "Sözcü", "Cumhuriyet") +
            story("Tekirdağ'da kamyon ile otomobil kafa kafaya çarpıştı: 1 ölü", "Hürriyet", "Milliyet", "A Haber") +
            story("Kalkınma Yolu'nda tarihi imza", "TRT Haber", "Anadolu Ajansı") +
            story("MSB: S-400'lerin sahipliğinden çıkma sürecini başlattık", "Yeni Şafak", "Karar")
        val lines = Digest.choose(ranked, AppSettings(onboarded = true), now, digest = true).map { it.line }
        assertEquals(lines.toString(), 1, lines.count { Digest.incident(it) })
        assertTrue(lines.toString(), lines.none { "zincirleme kazada karar" in it })
        assertTrue(lines.toString(), lines.any { "S-400" in it })
        // Five outlets, or three or more dead in the accident itself, pass the limit.
        val big = story("Ankara'da zincirleme kaza: 4 kişi hayatını kaybetti", "Sabah", "NTV", "Habertürk")
        val both = Digest.choose(big + story("Tekirdağ'da kamyon ile otomobil kafa kafaya çarpıştı: 1 ölü", "Hürriyet", "Milliyet", "A Haber") +
            story("Kalkınma Yolu'nda tarihi imza", "TRT Haber", "Anadolu Ajansı"), AppSettings(onboarded = true), now, digest = true).map { it.line }
        assertEquals(both.toString(), 2, both.count { Digest.incident(it) })
    }

    @Test fun aReactionToTheDaysEventIsTheSameSubject() {
        // 24 Dec, 21:00: the KAAN flight and Erdoğan's words on it were two of the three lines.
        fun one(title: String, source: String, ago: Double) = a(title, source, ago)
        val ranked = listOf(
            one("KAAN'ın P1 prototipi ilk uçuşunu gerçekleştirdi", "NTV", 1.0),
            one("Gökyüzünde milli gurur: KAAN P1 ilk uçuşunu yaptı", "Sözcü", 1.1),
            one("Milli savaş uçağı KAAN ilk uçuşunu gerçekleştirdi", "Karar", 1.2),
            one("Cumhurbaşkanı Erdoğan: Türkiye Yüzyılı, KAAN’ın kanatlarında yükselecek", "NTV", 0.9),
            one("Cumhurbaşkanı Erdoğan: Türkiye Yüzyılı, KAAN’ın kanatlarında yükselişini sürdürecek", "Milliyet", 0.95),
            one("Cumhurbaşkanı Erdoğan: Milli muharip uçak KAAN'ın seri üretime esas prototipi ilk uçuşunu gerçekleştirdi", "Anadolu Ajansı", 0.97),
            one("Mansur Yavaş, Özgür Özel'i ziyaret edecek", "Sözcü", 0.8),
            one("Mansur Yavaş'tan Özgür Özel'e ziyaret", "Cumhuriyet", 0.85),
            one("Van'da yolcu otobüsü devrildi: 12 yaralı", "Yeni Şafak", 1.5),
            one("Van'da yolcu otobüsü şarampole yuvarlandı", "Habertürk", 1.6),
        )
        val lines = Digest.choose(ranked, AppSettings(onboarded = true), now, digest = true).map { it.line }
        assertEquals(lines.toString(), 1, lines.count { "KAAN" in it })
        // Two stories that only share a place stay apart.
        fun entry(vararg titles: String) = titles.map { one(it, "X", 1.0) }.let { Digest.Entry(it[0], it[0].title, it) }
        val news = setOf("van", "özel", "kaan")
        assertFalse(Digest.sameTopic(entry("Van'da yolcu otobüsü devrildi: 12 yaralı", "Van'da yolcu otobüsü şarampole yuvarlandı"),
            entry("Van'da 4,1 büyüklüğünde deprem", "Van'da korkutan deprem"), news))
        // A politician who speaks in one story and is visited in another: two subjects.
        assertFalse(Digest.sameTopic(entry("Özgür Özel: Erken seçim şart", "Özgür Özel: Seçim bir an önce yapılmalı"),
            entry("Mansur Yavaş, Özgür Özel'i ziyaret edecek", "Mansur Yavaş'tan Özgür Özel'e ziyaret"), news))
        // Erdoğan's words on KAAN are about KAAN.
        assertTrue(Digest.sameTopic(entry("KAAN'ın P1 prototipi ilk uçuşunu gerçekleştirdi", "Milli savaş uçağı KAAN ilk uçuşunu gerçekleştirdi"),
            entry("Cumhurbaşkanı Erdoğan: Türkiye Yüzyılı, KAAN’ın kanatlarında yükselecek", "Cumhurbaşkanı Erdoğan'dan KAAN paylaşımı"), news))
    }
}
