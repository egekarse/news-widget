package com.ege.newswidget

/** The part of the app's settings that the shared rules read, at the app's defaults. Nobody's own settings reach the server. */
class AppSettings(val sensitivity: Sensitivity) {
    val singleBreaking = false
    val alertsFrom = 0L
    val alertWords = emptyList<String>()
    val notified = emptyList<String>()
    val digestSeen = emptyList<String>()
    fun shows(a: Article) = allows(a)
    @Suppress("UNUSED_PARAMETER") fun allows(a: Article) = true
}
