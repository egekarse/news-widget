package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class ArticleLinksTest {
    private val host = "test-kesit.web.app"
    private val url = "https://www.karar.com/gundem/istanbul-haberi-1234?a=1&b=ü"
    private fun wrap(value: String) = "https://$host/h#" +
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray())

    @Test fun aSharedStoryHasOnlyAnArticleAddressAndAnIndependentSource() {
        val link = ArticleLinks.share(url, host)
        assertEquals(wrap(url), link)
        val story = ArticleLinks.parse(link, host)!!
        assertEquals("Karar", story.source)
        assertEquals(url, story.link)
        assertEquals("", story.title)
        assertEquals("", story.content)
        val google = "https://news.google.com/rss/articles/abc_123-4?oc=5"
        assertEquals(google, ArticleLinks.parse(ArticleLinks.share(google, host), host)?.link)
    }

    @Test fun keepWorkingSharesUntilActivation() {
        assertEquals(url, ArticleLinks.share(url, ""))
        assertNull(ArticleLinks.parse(wrap(url), ""))
        val custom = "https://myownsite.example/posts/1"
        assertEquals(custom, ArticleLinks.share(custom, host))
    }

    @Test fun rejectForeignOriginsAuthLinksAndUnexpectedPayloads() {
        listOf("javascript:alert(1)", "http://127.0.0.1/test", "https://localhost/news",
            "https://karar.com.fake.example/news", "https://person@karar.com/test",
            "https://karar.com:8080/news", "https://news.google.com/other",
            "https://karar.com/abc\nFake title", url + "a".repeat(2048)).forEach {
            assertNull(it, ArticleLinks.parse(wrap(it), host))
        }
        assertNull(ArticleLinks.parse(wrap(url), "other.web.app"))
        assertNull(ArticleLinks.parse(wrap(url).replace("/h#", "/__/auth/links#"), host))
        assertNull(ArticleLinks.parse("https://$host/h#*!", host))
    }
}
