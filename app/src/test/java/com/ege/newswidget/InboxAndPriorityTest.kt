package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class InboxAndPriorityTest {
    private val now = 50_000_000L
    private val quake = "Van'da 5,7 büyüklüğünde deprem"
    private fun reports(title: String, count: Int) = (1..count).map {
        Article(title, "https://example.org/$it", "Gazete $it", now)
    }
    private fun alerts(news: List<Article>, settings: AppSettings = AppSettings()) =
        Breaking.candidates(news.take(1), news, emptyList(), settings, now)

    @Test fun tappingADigestFindsItsOwnGroupEvenAfterOtherAlertsArrive() {
        val article = reports(quake, 1).first()
        val first = Notice(now, NoticeKind.DAILY, listOf(article to quake))
        val entries = listOf(first.copy(sentAt = now + 10), first.copy(kind = NoticeKind.BREAKING), first)
        assertEquals(2, digestPosition(decodeNotices(encodeNotices(entries)), now))
        assertEquals(0, digestPosition(entries, now - 1))
    }

    @Test fun eachDirectionAndSelectionHasItsOwnDrawable() {
        val icons = listOf(1, -1).flatMap { listOf(voteIcon(it, true), voteIcon(it, false)) }
        assertEquals(4, icons.distinct().size)
        assertTrue(icons.none { it == 0 })
    }

    @Test fun labelsAndWireVolumeAloneDoNotInterruptEvenOnHigh() {
        val preferences = AppSettings(singleBreaking = true, sensitivity = Sensitivity.HIGH)
        for (headline in listOf(
            "Son dakika: Fenerbahçe yeni transferini duyurdu",
            "Son dakika: Valilik duyurdu, okullar tatil edildi",
            "Son dakika: İzmir'deki fabrikada patlama meydana geldi",
            "Son dakika: Ticari araçlarda kamera zorunluluğu ertelendi",
            "Son dakika: Başkentte yasa dışı bahis operasyonu düzenlendi",
            "Son dakika: Merkez Bankası faiz kararını yarın açıklayacak",
            "Son dakika: Merkez Bankası rezervlerini artırdı",
            "Son dakika: Ateşkes ilan edildi iddiası yalanlandı",
            "Son dakika: İstanbul'da deprem tatbikatı 15.30'da başladı",
            "Van'da 5,7 büyüklüğünde deprem: Dondurucu soğukta arama kurtarma çalışmaları sürüyor",
            "Son dakika: Van'da 5,7 büyüklüğünde deprem anı kamerada",
            "Son dakika: Van'da 4,9 büyüklüğünde deprem",
            "Son dakika: MHP'de kurultay tarihi belli oldu"
        )) {
            assertTrue(headline, alerts(reports(headline, 1), preferences).isEmpty())
            assertTrue(headline, alerts(reports(headline, 7), preferences).isEmpty())
        }
    }

    @Test fun decisiveReportsCanArriveEarlyButOneHeadlineDoesNotConfirmItself() {
        val marked = reports("Son dakika: $quake", 1)
        assertTrue(alerts(marked).isEmpty())
        assertEquals(1, alerts(marked, AppSettings(singleBreaking = true)).size)
        assertEquals(1, alerts(reports(quake, 2)).size)
        assertTrue(alerts(reports(quake, 1) + reports("$quake iddiası yalanlandı", 2).last()).isEmpty())
        assertTrue(alerts(reports("Son dakika: Van'da 5,7 büyüklüğünde deprem tatbikatı yapıldı", 5)).isEmpty())
        assertEquals(1, alerts(reports("Gazze'de ateşkes yürürlüğe girdi", 2)).size)
        assertTrue(alerts(reports("Son dakika: Gazze'de ateşkes görüşmeleri sürüyor", 7)).isEmpty())
    }

    @Test fun lessCertainEventsNeedProminenceAndDifferentHeadlines() {
        val same = reports("Başkentte yolcu uçağı düştü", 4)
        assertTrue(alerts(same).isEmpty())
        val varied = same.dropLast(1) + same.last().copy(title = "Başkentte yolcu uçağı düştü, ekipler bölgede")
        // Three outlets still wait for Google's front page; the fourth makes it news without it (Ege, Dec 28).
        assertTrue(Breaking.candidates(emptyList(), varied.drop(1), emptyList(), AppSettings(), now).isEmpty())
        assertEquals(1, Breaking.candidates(emptyList(), varied, emptyList(), AppSettings(), now).size)
        assertEquals(1, alerts(varied).size)
    }

    @Test fun locationAndMagnitudeDistinguishAnUpdateFromAnotherEarthquake() {
        val initial = reports(quake, 1).first()
        assertTrue(Breaking.sameStory(initial, initial.copy(title =
            "Van'ın Muradiye ilçesinde 5.7 büyüklüğünde deprem! AFAD ve İçişleri Bakanı açıklama yaptı")))
        assertFalse(Breaking.sameStory(initial, initial.copy(title = "İzmir'de 5,7 büyüklüğünde deprem")))
        assertFalse(Breaking.sameStory(initial, initial.copy(title = "Van'da 6,1 büyüklüğünde deprem")))
    }

    @Test fun theDailyDigestKeepsThePlaceWhenAHeadlineAddsAnEarthquakeFollowUp() {
        val stories = reports(quake, 3)
        val first = stories[0].copy(title = "Van'da 5,7 büyüklüğündeki deprem sonrası görüntüler")
        val followUp = stories[1].copy(title = "Van'da meydana gelen 5,7 büyüklüğündeki depremde son durum")
        val other = stories[2].copy(title = "İzmir’de meydana gelen 5,7 büyüklüğündeki depremde son durum")
        assertTrue(Breaking.sameStory(first, followUp))
        assertFalse(Breaking.sameStory(followUp, other))
        val entries = Digest.choose(listOf(first, followUp, other), AppSettings(), now)
        assertEquals(2, entries.size)
        assertTrue(entries.any { it.related.containsAll(listOf(first, followUp)) })
    }

    @Test fun shortTrackedTermsNeverMatchInsideUnrelatedWords() {
        assertFalse(Breaking.follows("Son dakika haberi", "AB"))
        assertTrue(Breaking.follows("AB'nin yeni kararı", "ab"))
        assertFalse(Breaking.follows("Bugün", ""))
    }

    @Test fun inboxKeepsThePostedTextItsOriginalLinksAndOnlyTheLatestFiftyCards() {
        val daily = Notice(now, NoticeKind.DAILY, reports(quake, 3).map { it to "Yeni satır: ${it.source}" })
        val follow = Notice(now + 1, NoticeKind.FOLLOWING, listOf(daily.stories.last()))
        val entries = listOf(follow, daily)
        assertEquals(entries, decodeNotices("broken\n\n" + encodeNotices(entries)))
        val many = (60L downTo 1L).map { follow.copy(sentAt = it) }
        assertEquals(many.take(50), decodeNotices(encodeNotices(many)))
        assertTrue(decodeNotices(null).isEmpty())
    }

    @Test fun confirmedMajorNewsUsesTieredThresholds() {
        val same = reports("Başkentte yolcu uçağı düştü", 3)
        val varied = same.take(1) + same[1].copy(title = "Başkentte yolcu uçağı düştü, ekipler bölgede") + same.last()
        assertEquals(1, alerts(varied).size)
        assertTrue(alerts(varied.take(2)).isEmpty())
        assertEquals(1, alerts(varied.take(2), AppSettings(sensitivity = Sensitivity.HIGH)).size)
        assertTrue(alerts(varied, AppSettings(sensitivity = Sensitivity.LOW)).isEmpty())
        assertTrue(alerts(same).isEmpty())
        assertTrue(alerts(varied, AppSettings(muted = listOf("Gazete 2"))).isEmpty())
        val marked = varied.map { it.copy(title = "Son dakika: " + it.title) }
        assertEquals(1, Breaking.candidates(emptyList(), marked, emptyList(), AppSettings(), now).size)
        assertTrue(Breaking.candidates(emptyList(), varied, emptyList(), AppSettings(), now).isEmpty())
    }

    @Test fun unusableOrRepeatedLineDoesNotConsumeAnAlertSlot() = kotlinx.coroutines.runBlocking {
        val stories = reports(quake, 5).map { listOf(it) }
        var calls = 0
        val result = Breaking.prepareAlerts(stories, 1, AppSettings(notified = listOf("eski"))) {
            calls++
            when (calls) {
                1 -> null
                2 -> it.first() to "Eski"
                else -> it.first() to quake
            }
        }
        assertEquals(3, calls)
        assertEquals(quake, result.single().second)
        assertTrue(Breaking.prepareAlerts(stories, 0, AppSettings()) { error("No room") }.isEmpty())
    }

    @Test fun aBuildingCollapseReportedByManyOutletsBecomesAnAlertAndLeadsGundem() {
        val konya = listOf(
            "Konya'da 5 katlı bina çöktü! Arama kurtarma çalışmaları sürüyor",
            "Konya'da 5 katlı bina çöktü",
            "Son dakika: Konya Selçuklu'da 5 katlı apartman çöktü",
        ).mapIndexed { i, title -> Article(title, "https://example.org/k$i", "Gazete $i", now) }
        assertEquals(1, alerts(konya).size)
        // A lone outlet or a follow-up about the rescue is still not an interrupt.
        assertTrue(alerts(konya.take(1)).isEmpty())
        assertTrue(alerts(reports("Konya'da çöken binada arama kurtarma çalışmaları sürüyor", 4)).isEmpty())
        assertFalse(AlertPriority.disaster("Selçuklu Belediyesi yeni parkı açtı"))
        assertTrue(Gundem.publicOutcome("Konya'da 5 katlı bina çöktü"))

        val other = (1..6).map { Article("Erdoğan Halisdemir'in kızını kabul etti", "https://example.org/e$it", "Ajans $it", now - 3 * 3_600_000L) }
        val ranked = Gundem.rank(other.take(1) + konya.take(1), other.drop(1) + konya.drop(1), now)
        assertTrue(ranked.first().title.startsWith("Konya"))
    }

    private fun varied(headline: String) = listOf(headline, "Son dakika: " + headline, headline + ", ekipler bölgede")
        .mapIndexed { i, title -> Article(title, "https://example.org/v$i", "Yayın $i", now) }

    @Test fun localTurkishEventsAlertWhenSeveralOutletsReportThem() {
        for (headline in listOf(
            "Askeri kargo uçağı düştü",
            "Kayseri'de eğitim uçağı düştü",
            "Ankara-İstanbul otoyolunda zincirleme kaza",
            "Bolu Dağı'nda tır devrildi, yol trafiğe kapandı",
            "Hatay'da 2 asker şehit oldu",
            "Antalya'da orman yangını: 3 mahalle tahliye edildi",
            "İstanbul Boğazı gemi trafiğine kapatıldı",
            "Metro istasyonunda izdiham: çok sayıda yaralı var",
            "Fabrikada kimyasal sızıntı, işçiler hastaneye kaldırıldı",
            "Kar nedeniyle Erzurum il genelinde okullar tatil edildi",
            "Belediye başkanı Ahmet Yılmaz gözaltına alındı",
            "Türkiye genelinde internet erişiminde sorun yaşanıyor",
            "Borsa İstanbul'da devre kesici devreye girdi",
            "Dolar rekor kırdı, 45 lirayı aştı",
            "Sabiha Gökçen Havalimanı uçuşlara kapatıldı",
            "Ankara'da apartmanda doğalgaz patlaması",
            "Okulda silahlı saldırı: öğrenciler tahliye edildi",
        )) assertEquals(headline, 1, alerts(varied(headline)).size)
    }

    @Test fun routineLocalReportsStayQuiet() {
        for (headline in listOf(
            "Bakan Yerlikaya: emniyet müdürü görevden alındı",
            "Belediye başkan yardımcısı gözaltına alındı",
            "Ankara'da elektrik kesintisi yaşanacak",
            "Borsa güne düşüşle başladı",
            "Kadıköy'de silahlı saldırı: 1 yaralı",
            "Bakan yardımcısı görevden alındı",
        )) assertTrue(headline, alerts(varied(headline)).isEmpty())
        // A single outlet is still not enough for the broad events.
        assertTrue(alerts(varied("Hatay'da 2 asker şehit oldu").take(1)).isEmpty())
    }

    @Test fun anyMinisterResigningIsADecision() {
        assertEquals(1, alerts(reports("Ticaret Bakanı Ömer Bolat istifa etti", 2)).size)
        assertTrue(AlertPriority.decisive("Adalet Bakanı Yılmaz Tunç görevden alındı"))
        assertFalse(AlertPriority.decisive("İçişleri Bakanının görevden alındığı iddiası yalanlandı"))
    }

    private fun spread(vararg titles: String) =
        titles.mapIndexed { i, title -> Article(title, "https://example.org/s$i", "Kaynak $i", now) }

    @Test fun aStoryManyOutletsCarryAtOnceAlertsWhateverItIsAbout() {
        val release = spread(
            "SON DAKİKA! Cem Küçük ve Tahir Sarıkaya tahliye edildi",
            "Son dakika: Cem Küçük ve Tahir Sarıkaya tahliye edildi",
            "Cem Küçük ve Tahir Sarıkaya tahliye edildi",
            "Cem Küçük ve Tahir Sarıkaya cezaevinden çıktı",
        )
        assertEquals(1, alerts(release).size)
        assertTrue(alerts(release.take(3)).isEmpty())
        // Off Google's front page the breadth alone is not enough.
        assertTrue(Breaking.candidates(emptyList(), release, emptyList(), AppSettings(), now).isEmpty())

        val wage = spread(
            "Özgür Özel: Asgari ücret 35 bin 500 lira olmalı",
            "Özgür Özel asgari ücret için 35 bin 500 lira dedi",
            "CHP lideri Özgür Özel: Asgari ücret 35 bin 500 lira olmalı",
            "Özgür Özel'den asgari ücret çağrısı: 35 bin 500 lira",
        )
        assertEquals(1, alerts(wage).size)

        val album = spread(
            "Ünlü şarkıcı Ayla Demir yeni albümünü duyurdu",
            "Ayla Demir yeni albümünü duyurdu, tarih belli",
            "Ayla Demir'in yeni albümü geliyor: şarkıcı duyurdu",
            "Şarkıcı Ayla Demir yeni albümünü sevenleriyle paylaştı",
        )
        assertTrue(alerts(album).isEmpty())
    }

    @Test fun announcedMinimumWageAlertsEvenOffTheFrontPage() {
        for (headline in listOf(
            "2027 asgari ücret belli oldu",
            "Son dakika: Asgari ücret açıklandı! İşte yeni rakam",
            "Bakan Işıkhan 2027 yılı asgari ücretini açıkladı",
            "Asgari ücret net 28 bin 500 TL oldu",
            "Memur ve emekli zammı belli oldu",
        )) assertTrue(headline, AlertPriority.decisive(headline))
        for (headline in listOf(
            "Asgari ücret ne zaman açıklanacak?",
            "Türk-İş asgari ücret talebini açıkladı",
            "Asgari ücret için kulis: rakam belli oldu mu",
            "Asgari ücret 30 bin lira olmalı",
            "Asgari ücret tahmini açıklandı",
            "Asgari ücret açıklandı mı?",
        )) assertFalse(headline, AlertPriority.decisive(headline))
        val announced = spread(
            "2027 asgari ücret belli oldu",
            "Son dakika: 2027 asgari ücret belli oldu",
            "2027 asgari ücret belli oldu: İşte yeni rakam",
            "Asgari ücret 2027 için belli oldu",
        )
        // Four outlets carry it but it is not in Google's top stories: still an alert.
        assertEquals(1, Breaking.candidates(emptyList(), announced, emptyList(), AppSettings(), now).size)
    }

    @Test fun clustersTheAnnouncementApartFromMeetingsAndRumours() {
        fun same(a: String, b: String) = Breaking.sameStory(Breaking.words(a), Breaking.words(b))
        val bbc = "Yeni asgari ücret 36 bin 521 lira oldu"
        val halk = "Son Dakika | Bakan Işıkhan açıkladı: 2027 için asgari ücret belli oldu"
        val diken = "Asgari ücret belli oldu: 36 bin 521 lira"
        assertTrue(same(bbc, halk)); assertTrue(same(bbc, diken)); assertTrue(same(halk, diken))
        assertTrue(same("Asgari ücrette 3. toplantı başladı", "Asgari Ücret Tespit Komisyonu toplandı"))
        assertFalse(same(bbc, "Asgari Ücret Tespit Komisyonu toplandı"))
        assertFalse(same(bbc, "Kulis: Yeni asgari ücret için rakam verildi"))
        assertFalse(same("Asgari ücret 36.521 lira oldu", "Asgari ücret 40.000 lira oldu"))
        assertTrue(same("Asgari ücret 36.521 lira oldu", bbc))
    }
}

