package com.ege.newswidget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Headlines from Ege's Oyun screenshots and the feed check of Dec 27. */
class TopicFilterTest {
    private fun a(title: String, source: String) = Article(title, "https://x.example/$source", source, 0)
    private fun keeps(topic: String, title: String, source: String, search: Boolean = false) =
        TopicFilter.fits(topic, a(title, source), search = search)

    @Test fun oyunDropsFilmAndTvFromMixedOutlets() {
        assertFalse(keeps("s:gaming", "Avengers: Secret Wars Çekimleri Başladı", "FRPNET"))
        assertFalse(keeps("s:gaming", "Harry Potter Dizisine Yeni Oyuncular Katıldı", "FRPNET"))
        assertFalse(keeps("s:gaming", "2026'nın En İyi Bilimkurgu Filmleri", "FRPNET"))
        assertFalse(keeps("s:gaming", "Marvel is Officially Rebooting The Hulk in 2027", "Polygon"))
        assertFalse(keeps("s:gaming", "Save 50% Off a 1-Year Paramount+ Premium (Ad-Free) Subscription", "IGN"))
    }

    @Test fun oyunKeepsGameStoriesEvenWithoutAKeyword() {
        assertTrue(keeps("s:gaming", "Mass Effect 5 footage appears online, showing planned features", "IGN"))
        assertTrue(keeps("s:gaming", "Avengers oyunu için yeni DLC duyuruldu", "FRPNET"))
        assertTrue(keeps("s:gaming", "Elden Ring Nightreign için yeni güncelleme yayınlandı", "FRPNET"))
        assertTrue(keeps("s:gaming", "Anything at all", "Oyungezer"))   // outlets wholly about games have no rule
    }

    @Test fun oyunSearchNeedsTheSubject() {
        assertFalse(keeps("s:gaming", "Google Play nedir, nasıl çalışır ve ne işe yarar - Pasquale Pillitteri", "Pasquale Pillitteri", search = true))
        assertTrue(keeps("s:gaming", "Yılın en iyi video oyunları belli oldu - NTV", "NTV", search = true))
    }

    @Test fun startupsSearchAndMixedOutlets() {
        assertFalse(keeps("s:startups", "BEŞİKTAŞ'TAN İTALYA ÇIKARMASI! Transferde sıcak gelişme - Fanatik", "Fanatik", search = true))
        assertTrue(keeps("s:startups", "Yerli girişim 5 milyon dolar yatırım aldı", "Webrazzi", search = true))
        assertFalse(keeps("s:startups", "Paribu hacklendi: Para çekme işlemleri geçici olarak durduruldu - Swipeline", "Swipeline"))
        assertTrue(keeps("s:startups", "Fintek girişimi Colendi yeni yatırım turunu tamamladı", "Swipeline"))
    }

    @Test fun otherCategories() {
        assertFalse(keeps("s:logistics", "Maserati’nin iki ikonik modeli Türkiye’ye geliyor", "Taşıma Dünyası"))
        assertTrue(keeps("s:logistics", "Liman konteyner trafiğinde rekor", "Taşıma Dünyası"))
        assertFalse(keeps("s:marketing", "TUSAŞ’tan KAAN’a yönelik eleştirilere yanıt", "Marketing Türkiye"))
        assertTrue(keeps("s:marketing", "Boyner yeni yıl reklam filmini yayınladı", "Marketing Türkiye"))
        assertFalse(keeps("s:marketing", "Friday, Dec. 18 Daily Cable News Ratings: Gutfeld! Wins Prime", "Adweek"))
        assertFalse(keeps("s:energy", "Tesla Delivers 1st Customer Cybercab Just Before Christmas", "CleanTechnica"))
        assertTrue(keeps("s:energy", "The world’s largest offshore wind farm just generated its first power", "Electrek"))
        assertFalse(keeps("s:crypto", "Microsoft Warns of Unpatched Windows File-Sharing Flaw", "The Defiant"))
    }
}
