package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class StoryLikesTest {
    private val story = Article("Ankara metrosunda yeni istasyon açıldı", "https://example.com/news", "Karar", 0)

    @Test fun likesAreReversibleAcrossRestartsAndHeadlineChanges() {
        val likes = StoryLikes()
        assertTrue(likes.set(story, true))
        assertFalse(likes.set(story, true))
        val raw = likes.encode()
        assertFalse(raw.contains(story.link))
        val restored = StoryLikes().apply { restore(raw) }
        assertEquals(setOf(heartId(story.link)), restored.ids())
        assertTrue(restored.bonus("Ankara metrosunda sefer saatleri değişti") > 0f)
        assertEquals(0f, restored.bonus("Ankara bugün yağmurlu"))
        assertTrue(restored.set(story.copy(title = "Değişti"), false))
        assertEquals(0f, restored.bonus(story.title))
        assertTrue(restored.ids().isEmpty())
    }

    @Test fun undoDoesNotRemoveAnotherLike() {
        val likes = StoryLikes()
        likes.set(story, true)
        likes.set(story.copy(link = "https://example.com/another"), true)
        likes.set(story, false)
        assertTrue(likes.bonus(story.title) > 0f)
        likes.restore("")
        assertEquals(0f, likes.bonus(story.title))
    }
}
