package com.ege.newswidget

import org.json.JSONObject

/**
 * The same story for iPhones. iOS doesn't wake an app reliably for a silent message, so this one is shown by iOS itself and has
 * to fit its reader before it leaves: the topics carry the frequency, the hourly limit and the night. Hidden words and outlets
 * never leave the phone; whoever has them isn't in these topics until Apple lets the app drop a message (docs/SUNUCU.md).
 */
internal object ApplePush {
    /** The hourly limits the app offers. A condition can name five topics at most. */
    val LIMITS = listOf(1, 2, 3, 5, 10)

    /** At night only to phones whose owner switched the quiet nights off; they are in both topics. */
    fun topic(region: Region, level: Sensitivity, limit: Int, night: Boolean) =
        "ios_" + (if (night) "gece" else "son-dakika") + "_${region.name}_${level.name}_$limit"

    private fun aps(s: PushStory) = JSONObject()
        // The phone's own language: the app holds the words under this name.
        .put("alert", JSONObject().put("title-loc-key", "alert.breaking").put("subtitle", s.articles.first().source).put("body", s.line))
        .put("sound", "default").put("interruption-level", "time-sensitive").put("thread-id", "breaking")
        // The app's own part looks at it before it is shown.
        .put("mutable-content", 1)

    /** FCM's limit for a topic counts the whole message, so the visible part takes room from the headlines. Whole ones only. */
    fun fitted(s: PushStory): PushStory {
        val room = PushStory.LIMIT - aps(s).toString().toByteArray().size
        var kept = s.articles
        while (kept.size > 1 && PushStory.size(s.copy(articles = kept).data()) > room) kept = kept.dropLast(1)
        return s.copy(articles = kept)
    }

    fun message(d: Decision): JSONObject? {
        val open = LIMITS.filter { d.inHour <= it }
        if (open.isEmpty()) return null
        val story = fitted(d.story)
        // One headline with a very long address can still be too much; FCM would refuse it.
        if (PushStory.size(story.data()) + aps(story).toString().toByteArray().size > 2000) return null
        val m = JSONObject().put("data", JSONObject(story.data())).put("apns", JSONObject()
            .put("headers", JSONObject().put("apns-push-type", "alert").put("apns-priority", "10").put("apns-collapse-id", story.id)
                // Old news isn't delivered to a phone that was off.
                .put("apns-expiration", ((story.sentAt + PushStory.FRESH) / 1000).toString()))
            .put("payload", JSONObject().put("aps", aps(story))))
        val topics = open.map { topic(story.region, d.level, it, d.night) }
        return if (topics.size == 1) m.put("topic", topics[0]) else m.put("condition", topics.joinToString(" || ") { "'$it' in topics" })
    }
}
