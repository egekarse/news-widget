package com.ege.newswidget

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RightsTest {
    private fun story(source: String, image: String = "https://ornek.example/foto.jpg") = Article("Başlık", "https://ornek.example/haber", source, 1L, image = image)

    @After fun clear() = Rights.use(emptyMap())

    @Test fun agencyPhotosAreNeverShown() {
        for (s in listOf("Anadolu Ajansı", "AA", "İhlas Haber Ajansı", "DHA", "Demirören Haber Ajansı", "AFP", "Agence France-Presse")) {
            assertFalse(s, Rights.photosAllowed(story(s)))
            assertEquals("", Rights.photo(story(s)))
        }
        // The file can't bring them back.
        Rights.use(Rights.parse("""{"surum":1,"yayinlar":{"aa":{"foto":true}}}"""))
        assertFalse(Rights.photosAllowed(story("Anadolu Ajansı")))
    }

    @Test fun otherOutletsKeepTheirPhotosUntilTheFileSaysOtherwise() {
        assertEquals("https://ornek.example/foto.jpg", Rights.photo(story("NTV")))
        Rights.use(Rights.parse("""{"surum":1,"yayinlar":{"ntv":{"foto":false},"sozcu":{"metin":false,"ozet":false}}}"""))
        assertEquals("", Rights.photo(story("NTV")))
        assertTrue(Rights.textAllowed(story("NTV")))
        assertFalse(Rights.textAllowed(story("Sözcü")))
        assertFalse(Rights.summaryAllowed(story("Sözcü")))
        assertTrue(Rights.photosAllowed(story("Sözcü")))
    }

    @Test fun aBrokenFileChangesNothing() {
        assertEquals(emptyMap<String, Rights.Rule>(), Rights.parse("""{"surum":1}"""))
        assertTrue(runCatching { Rights.parse("not json") }.isFailure)
    }

    @Test fun theReaderShowsTheWholeStoryOnlyFromTheFeed() {
        val text = "<p>" + "Örnek haber metni. ".repeat(40) + "</p>"
        val fromFeed = Article("Haber", "https://ornek.example/haber", "NTV", 1L, content = text)
        assertTrue(ArticleText.original(fromFeed) != null)
        Rights.use(Rights.parse("""{"surum":1,"yayinlar":{"ntv":{"metin":false}}}"""))
        assertEquals(null, ArticleText.original(fromFeed))
    }
}
