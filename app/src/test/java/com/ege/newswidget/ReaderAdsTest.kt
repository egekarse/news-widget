package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class ReaderAdsTest {
    private fun para(n: Int) = Block.Para("a".repeat(n))
    private val photo = Block.Img("https://example.org/photo")

    @Test fun shortStoriesAndUnbrokenTextHaveOnlyAnEndSlot() {
        assertEquals(listOf(2), readerAdBreaks(listOf(photo, para(1200), para(1199))))
        assertEquals(listOf(0), readerAdBreaks(listOf(para(10000))))
        assertEquals(listOf(1), readerAdBreaks(listOf(para(2180), para(300))))
        assertTrue(readerAdBreaks(listOf(photo)).isEmpty())
        assertTrue(readerAdBreaks(emptyList()).isEmpty())
    }

    @Test fun preferTheMiddleButDoNotPlaceAnAdNextToAnImage() {
        assertEquals(listOf(1), readerAdBreaks(listOf(photo, para(1200), para(1200))))
        assertEquals(listOf(0), readerAdBreaks(listOf(para(1200), para(600), photo, para(1800))))
        assertEquals(listOf(1), readerAdBreaks(listOf(para(2200), para(1400), para(3599))))
    }

    @Test fun longStoriesHaveAtMostTwoSeparatedBreaksAndNoExtraFooter() {
        assertEquals(listOf(1, 3), readerAdBreaks(List(6) { para(1200) }))
        assertEquals(listOf(9, 19), readerAdBreaks(List(30) { para(1500) }))
        assertEquals(listOf(0), readerAdBreaks(listOf(para(4600), para(5000))))
        assertEquals(listOf(0), readerAdBreaks(listOf(para(3400), para(500), para(3300))))
    }
}
