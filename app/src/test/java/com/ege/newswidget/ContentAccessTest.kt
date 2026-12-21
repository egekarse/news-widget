package com.ege.newswidget

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class ContentAccessTest {
    @Test fun rejectRestrictedFeedsBeforeExtractingText() {
        val text = "<p>" + "Sample news text. ".repeat(40) + "</p>"
        val story = Article("Story", "https://example.org", "Example", 1L, content = text)
        assertNotNull(ArticleText.original(story))
        for (marker in listOf(
            """<script type="application/ld+json">{"isAccessibleForFree":false}</script>""",
            """<meta itemprop="isAccessibleForFree" content="False">""",
            """<meta property="article:content_tier" content="locked">""",
            """<meta name="article:content_tier" content="metered">""",
        )) {
            assertNull(ArticleText.original(story.copy(content = marker + text)))
        }
    }
}
