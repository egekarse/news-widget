package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HalitPackageTest {
    @Test fun englishListsAreCategoriesWithoutRepeats() {
        val categories = PRESET_TOPICS.map { it.id }.toSet() + "gundem"
        assertTrue(ENGLISH_FEEDS.keys.all { it in categories })
        for (list in ENGLISH_FEEDS.values) {
            assertTrue(list.size >= 2)
            assertEquals(list.size, list.distinctBy { it.url }.size)
            assertEquals(list.size, list.distinctBy { it.name }.size)
            assertTrue(list.all { it.url.startsWith("https://") && !it.url.startsWith("https://news.google.com/") })
        }
    }

    @Test fun newsLanguagePicksEditions() {
        assertEquals(listOf(Region.TURKIYE), ContentLanguage.TR.editions)
        assertEquals(listOf(Region.WORLD), ContentLanguage.EN.editions)
        assertEquals(listOf(Region.TURKIYE, Region.WORLD), ContentLanguage.BOTH.editions)
        assertEquals(ContentLanguage.TR, AppSettings().contentLanguage)
    }

    @Test fun googlePromoLineIsDropped() {
        assertTrue(ArticleText.promo("'u Favori Basketbol kaynağınız olarak kullanın"))
        assertTrue(ArticleText.promo("Add Eurohoops as a preferred source on Google"))
        assertFalse(ArticleText.promo("Google, Türkiye'deki yatırımlarını artıracağını açıkladı."))
    }

    @Test fun advancedQuery() {
        assertEquals(listOf("deprem", "\"İzmir Körfezi\""), AdvancedSearch.terms("deprem \"İzmir Körfezi\""))
        val q = AdvancedSearch.query(listOf("deprem"), listOf("magazin"), listOf("aa.com.tr", "ntv.com.tr"), false, null, null, null)
        assertEquals("deprem -magazin (site:aa.com.tr OR site:ntv.com.tr)", q)
        val out = AdvancedSearch.query(listOf("deprem"), emptyList(), listOf("aa.com.tr"), true, "7d", null, null)
        assertEquals("deprem -site:aa.com.tr when:7d", out)
        val day = 1_798_243_200_000L // 26 Dec 2026, UTC midnight
        assertEquals("x after:2026-12-25 before:2026-12-27", AdvancedSearch.query(listOf("x"), emptyList(), emptyList(), false, null, day, day))
        val a = Article("İzmir'de deprem", "https://e.org/1", "AA", day + 3600_000L, summary = "Körfez")
        assertTrue(AdvancedSearch.fits(a, listOf("izmir"), emptyList(), day, day))
        assertFalse(AdvancedSearch.fits(a, listOf("izmir"), listOf("körfez"), null, null))
        assertFalse(AdvancedSearch.fits(a, emptyList(), emptyList(), day + 2 * 86_400_000L, null))
    }

    @Test fun wordsBecomeChipsOnce() {
        assertEquals("deprem Van", AdvancedSearch.add("deprem", "Van"))
        assertEquals("deprem Van", AdvancedSearch.add("deprem Van", "DEPREM"))
        assertEquals("deprem \"İzmir Körfezi\"", AdvancedSearch.add("deprem", "\"İzmir Körfezi\""))
        assertEquals("", AdvancedSearch.add("", "  "))
    }
}
