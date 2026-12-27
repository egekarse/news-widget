package com.ege.newswidget

/**
 * The part of the app's settings that the shared rules read: a phone at the app's defaults, and what such a phone would
 * have been sent. Nobody's own settings reach the server.
 */
data class AppSettings(
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    val notified: List<String> = emptyList(),
    val digestSeen: List<String> = emptyList(),
    val lastDigestAt: Long = 0L,
    val highlightTimes: List<Long> = emptyList(),
    val alertTimes: List<Long> = emptyList(),
) {
    val singleBreaking = false
    val alertsFrom = 0L
    val alertWords = emptyList<String>()
    val personalize = false
    fun shows(a: Article) = allows(a)
    @Suppress("UNUSED_PARAMETER") fun allows(a: Article) = true
}

/** Votes stay on the phone. */
internal class NotificationPreferences {
    @Suppress("UNUSED_PARAMETER") fun score(title: String) = 0
    @Suppress("UNUSED_PARAMETER") fun allows(story: List<Article>, settings: AppSettings) = true
    companion object { val NONE = NotificationPreferences() }
}

object ForYou { const val ID = "FORYOU" }
