package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoticeFormatTest {
    @Test fun followedWordIsTheTitleWithATurkishCapital() {
        assertEquals("Deprem", NoticeFormat.wordTitle("deprem"))
        assertEquals("İzmir", NoticeFormat.wordTitle("izmir"))
        assertEquals("Hızlı tren", NoticeFormat.wordTitle("hızlı tren"))
        assertEquals("ıspanak", NoticeFormat.wordTitle("ıspanak").lowercase(java.util.Locale.forLanguageTag("tr")))
        assertEquals("Ispanak", NoticeFormat.wordTitle("ıspanak"))
    }

    @Test fun theWordThatMatchedTheHeadline() {
        val story = listOf(Article("Kandilli: Ege Denizi'nde deprem", "https://x/1", "NTV", 0))
        assertEquals("deprem", NoticeFormat.matchedWord(story, listOf("Güneş paneli", "deprem")))
        assertNull(NoticeFormat.matchedWord(story, listOf("Güneş paneli")))
    }
}
