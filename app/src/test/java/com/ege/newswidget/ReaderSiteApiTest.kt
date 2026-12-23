package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderSiteApiTest {
    @Test fun merlinStoriesReadFromTheOutletsOwnArticleAddress() {
        assertEquals(
            "https://www.merlininkazani.com/api/article/265286?includeBody=true",
            ArticleText.siteApi("https://www.merlininkazani.com/10-dakikalik-yeni-tomb-raider-oynanis-videosu-haber-265286"),
        )
        assertEquals(
            "https://www.merlininkazani.com/api/article/265285?includeBody=true",
            ArticleText.siteApi("https://merlininkazani.com/unlu-twitch-yayincisi-haber-265285?utm_source=rss"),
        )
    }

    @Test fun otherLinksKeepTheNormalPage() {
        assertNull(ArticleText.siteApi("https://www.hurriyet.com.tr/gundem/haber-43423574"))
        assertNull(ArticleText.siteApi("https://www.merlininkazani.com/oyun/haberler"))
        assertNull(ArticleText.siteApi("https://evil.example/merlininkazani.com/x-265286"))
    }

    @Test fun googleNewsPagesAreNeverReadAsTheStory() {
        assert(!ArticleText.isStoryPage("https://news.google.com/rss/articles/CBMiXkFVX3lxTE1?oc=5"))
        assert(ArticleText.isStoryPage("https://www.hurriyet.com.tr/gundem/haber-43423574"))
    }
}
