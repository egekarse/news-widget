package com.ege.newswidget

import org.junit.Assert.*
import org.junit.Test

class NotificationFeedbackTest {
    private val now = 60_000_000L
    private val policy = Article("Tarım destekleri için yeni takvim", "a", "Ajans", now)
    private val other = Article("Antalya limanında deniz trafiği başladı", "b", "Ajans", now)
    private val daily = Notice(now, NoticeKind.DAILY, listOf(policy to policy.title, other to other.title))
    private val related = policy.copy(title = "Tarım destekleri için bütçe artırıldı", link = "c")

    @Test fun oneReversibleVotePerLineAndExistingHistoriesSurvive() {
        val old = "${now}\tDAILY\n${policy.title}\t${encode(listOf(policy))}\n${other.title}\t${encode(listOf(other))}"
        assertEquals(daily, decodeNotices(old).single())
        val likes = daily.rate(policy.link, 1)
        assertEquals(likes, likes.rate(policy.link, 1))
        assertEquals(daily, likes.rate(policy.link, -1).rate(policy.link, 0))
        val mixed = likes.rate(other.link, -1)
        assertEquals(mixed, decodeNotices(encodeNotices(listOf(mixed))).single())
        assertEquals(1, NotificationPreferences(listOf(mixed)).score(related.title))
        assertEquals(-1, NotificationPreferences(listOf(mixed)).score(other.title))
        assertEquals(daily, daily.rate("unknown", 1))
    }

    @Test fun votesOnlyRerankEligibleStoriesAndRespectPersonalization() {
        val prefs = NotificationPreferences(listOf(daily.rate(policy.link, 1)))
        val stories = listOf(other, related)
        val settings = AppSettings()
        assertEquals(related, Digest.choose(stories, settings, now, prefs).first().article)
        assertEquals(other, Digest.choose(stories, settings.copy(personalize = false), now, prefs).first().article)
        assertTrue(Breaking.candidates(emptyList(), stories, emptyList(), settings, now).isEmpty())
        assertEquals(0, prefs.score(other.title))
    }

    @Test fun readerAndFeedPenaltiesApplyOnlyToSharedContent() {
        val prior = mapOf("src:Ajans" to 2f, "kind:SPORTS" to 1f, "w:tarım" to 0.5f)
        val scores = prior.toMutableMap()
        reduceSimilarContent(scores, policy.title, Interests.Signal.DISLIKE.weight)
        assertEquals(prior, scores.filterKeys { !it.startsWith("avoid:") })
        assertEquals(0f, contentPenalty(scores, other.title))
        assertEquals(0f, contentPenalty(scores, "Tarım fuarı açıldı"))
        assertEquals(-4f, contentPenalty(scores, related.copy(source = "Yeni kaynak").title))
        assertEquals(-4f, contentPenalty(scores, policy.title))
    }

    @Test fun downvotesNeverMuteAnOutletCriticalNewsOrExplicitFollows() {
        val prefs = NotificationPreferences(listOf(daily.rate(policy.link, -1)))
        val s = AppSettings()
        assertFalse(prefs.allows(listOf(related), s))
        assertTrue(prefs.allows(listOf(other), s))
        assertTrue(prefs.allows(listOf(related), s.copy(alertWords = listOf("tarım"))))
        assertTrue(prefs.allows(listOf(related), s.copy(personalize = false)))
        val quake = policy.copy(title = "Van'da 5,7 büyüklüğünde deprem")
        val danger = NotificationPreferences(listOf(Notice(now, NoticeKind.BREAKING,
            listOf(quake to quake.title)).rate(quake.link, -1)))
        assertEquals(0, danger.score(quake.title))
        assertTrue(danger.allows(listOf(quake), s))
    }
}
