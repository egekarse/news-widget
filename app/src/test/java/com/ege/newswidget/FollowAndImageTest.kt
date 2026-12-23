package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowAndImageTest {
    private val match = Article("Galatasaray deplasmanda 3-1 kazandı ve liderliğini sürdürdü", "https://a.example/1", "Spor Kaynağı", 0L)

    @Test fun followedWordsShowSportsWithSportsOff() {
        val s = AppSettings(topics = listOf("TECHNOLOGY"), alertWords = listOf("Galatasaray"))
        assertFalse(s.shows(match))
        assertTrue(s.allows(match))
        assertTrue(s.showsStory(listOf(match)))
    }

    @Test fun mutedStillWinsOverFollowed() {
        val s = AppSettings(topics = listOf("TECHNOLOGY"), alertWords = listOf("Galatasaray"), mutedWords = listOf("deplasman"))
        assertFalse(s.showsStory(listOf(match)))
    }

    @Test fun sameImageInTwoSizesShowsOnce() {
        val big = "https://cdn.example.com/uploads/2026/12/ruzgar-1200x800.jpg"
        val small = "https://cdn.example.com/uploads/2026/12/ruzgar-300x200.jpg?v=2"
        assertEquals(ArticleText.imageKey(big), ArticleText.imageKey(small))
        val blocks = listOf(Block.Img(big), Block.Para("Metin"), Block.Img(small))
        assertEquals(1, ArticleText.withLead(blocks, small).count { it is Block.Img })
        assertEquals(ArticleText.imageKey("https://img.example.com/w_600/abc.jpg"), ArticleText.imageKey("https://img.example.com/w_1200/abc.jpg"))
    }

    @Test fun differentPicturesStay() {
        assertNotEquals(ArticleText.imageKey("https://x.example/images/123/original.jpg"), ArticleText.imageKey("https://x.example/images/456/original.jpg"))
        val blocks = listOf(Block.Img("https://x.example/a.jpg"), Block.Img("https://x.example/b.jpg"))
        assertEquals(2, ArticleText.withLead(blocks, "").count { it is Block.Img })
    }

    @Test fun widgetKeepsOneHeadlinePerStory() {
        val list = listOf(
            "Clint Eastwood 96 yaşında aramızdan ayrıldı",
            "Merkez Bankası faiz kararını açıkladı",
            "Hollywood efsanesi Clint Eastwood 96 yaşında hayatını kaybetti",
            "Clint Eastwood hayatını kaybetti",
        ).mapIndexed { i, s -> Article(s, "https://a.example/$i", "K$i", i.toLong()) }
        assertEquals(listOf(0, 1), Feeds.onePerStory(list).map { it.link.last().digitToInt() })
    }
}
