package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

/** Ege, Dec 28 ("Bazı terslikler"): a repeat six minutes later, weak choices, a suicide, and loaded headlines. */
class DigestDec28Test {
    private val now = 50_000_000_000L
    private fun story(key: String, vararg titles: String, minutes: Int = 60) =
        titles.mapIndexed { i, t -> Article(t, "https://example.org/$key$i", "Gazete $i", now - minutes * 60_000L) }
    private val crash = story("k", "Kırşehir'de feci kaza! Aynı aileden 4 kişi hayatını kaybetti", "Kırşehir'de TIR otomobile çarptı: Aynı aileden 4 kişi yaşamını yitirdi",
        "Kırşehir’de feci kaza. 4 kişi hayatını kaybetti", "Kırşehir'de tır otomobile çarptı, aynı aileden 4 kişi öldü")
    private val cuba = story("c", "ABD Küba'ya saldırdı", "Trump: ABD Küba'yı vurdu", "Haydut ABD, Küba'ya saldırdı", "ABD Küba'ya saldırı başlattı")
    private fun digest(list: List<Article>, s: AppSettings = AppSettings()) = Digest.choose(list, s, now, digest = true).map { it.line }

    @Test fun aStoryJustSentIsNotTheDigestsToo() {
        val sent = listOf("${now - 6 * 60_000L}|" + Breaking.norm("Kırşehir'de feci kaza! Aynı aileden 4 kişi hayatını kaybetti"))
        assertTrue(digest(crash + cuba).any { "Kırşehir" in it })
        assertTrue(digest(crash + cuba, AppSettings(sentStories = sent)).none { "Kırşehir" in it })
        // The day's big story from hours ago still belongs in it (Ege, Dec 24).
        assertTrue(digest(crash + cuba, AppSettings(sentStories = listOf("${now - 3 * 3_600_000L}|" + Breaking.norm(crash[0].title)))).any { "Kırşehir" in it })
    }

    @Test fun thePlainHeadlineTellsTheStory() {
        assertTrue(digest(crash).single().startsWith("Kırşehir'de TIR otomobile çarptı") || digest(crash).single().startsWith("Kırşehir'de tır otomobile çarptı"))
        assertTrue(digest(cuba).single() in setOf("ABD Küba'ya saldırdı", "ABD Küba'ya saldırı başlattı"))
        assertTrue(Digest.reaction("ABD'nin Küba'ya haydutça saldırması İstanbul'da protesto edildi"))
    }

    @Test fun aSuicideIsNeverANotification() {
        val head = story("m", "Lise müdürünün ölümünde 2 öğrenci tutuklandı", "Lise müdürünün ölümünde iki öğrenci tutuklandı", "Yapay zekayla şantaj: Lise müdürü intihar etti, 2 öğrenci tutuklandı")
        assertTrue(digest(head).isEmpty())
        assertNull(Highlights.pick(head, AppSettings(), now))
        assertFalse(Digest.suicide(story("i", "Kabil'de intihar saldırısı: 12 ölü", "İntihar bombacısı karakola saldırdı")))
    }
}
