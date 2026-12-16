package com.ege.newswidget

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

val Context.appStore by preferencesDataStore("app")

enum class AppThemeMode(val labelRes: Int) {
    WALLPAPER(R.string.theme_wallpaper), LIGHT(R.string.theme_light), DARK(R.string.theme_dark), BLACK(R.string.theme_black),
}

/** How many different outlets must run a story within the hour for an alert. */
enum class Sensitivity(val labelRes: Int, val outlets: Int) {
    LOW(R.string.sens_low, 5), NORMAL(R.string.sens_normal, 4), HIGH(R.string.sens_high, 3),
}

data class AppSettings(
    val home: Region = Region.TURKIYE,
    val regions: List<Region> = listOf(Region.TURKIYE, Region.WORLD, Region.SPAIN),
    val topics: List<String> = listOf(
        "TOP", LATEST, "WORLD", "s:economy", "BUSINESS", "TECHNOLOGY", "SCIENCE", "HEALTH", "SPORTS", "ENTERTAINMENT",
    ),
    val theme: AppThemeMode = AppThemeMode.WALLPAPER,
    val openInApp: Boolean = true,
    val breaking: Boolean = true,
    val breakingRegions: List<Region> = listOf(Region.TURKIYE),
    val alertWords: List<String> = emptyList(),
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    val muted: List<String> = emptyList(),
    val saved: List<Article> = emptyList(),
    val read: List<String> = emptyList(),
    val notified: List<String> = emptyList(),
    val askedNotif: Boolean = false,
    val digest: Boolean = true,
    val digestTimes: List<Int> = listOf(12 * 60, 21 * 60),
    /** null means the country the phone is in. */
    val digestRegion: Region? = null,
    val lastDigestAt: Long = 0L,
    val digestSeen: List<String> = emptyList(),
) {
    /** Home country first, then the others in list order. */
    fun tabs(): List<Region> = listOf(home) + regions.filter { it != home }
}

private object AK {
    val home = stringPreferencesKey("home")
    val regions = stringPreferencesKey("regions")
    val topics = stringPreferencesKey("topics")
    val theme = stringPreferencesKey("theme")
    val openInApp = booleanPreferencesKey("open_in_app")
    val breaking = booleanPreferencesKey("breaking")
    val breakingRegions = stringPreferencesKey("breaking_regions")
    val alertWords = stringPreferencesKey("alert_words")
    val sensitivity = stringPreferencesKey("sensitivity")
    val muted = stringPreferencesKey("muted")
    val saved = stringPreferencesKey("saved")
    val read = stringPreferencesKey("read")
    val notified = stringPreferencesKey("notified")
    val askedNotif = booleanPreferencesKey("asked_notif")
    val digest = booleanPreferencesKey("digest")
    val digestTimes = stringPreferencesKey("digest_times")
    val digestRegion = stringPreferencesKey("digest_region")
    val lastDigestAt = longPreferencesKey("last_digest_at")
    val digestSeen = stringPreferencesKey("digest_seen")
}

private fun lines(s: String?) = s?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

fun Preferences.appSettings(): AppSettings {
    val d = AppSettings()
    return AppSettings(
        home = enumOr(this[AK.home], d.home),
        regions = regionsOf(this[AK.regions]) ?: d.regions,
        topics = topicsOf(this[AK.topics]) ?: d.topics,
        theme = enumOr(this[AK.theme], d.theme),
        openInApp = this[AK.openInApp] ?: d.openInApp,
        breaking = this[AK.breaking] ?: d.breaking,
        breakingRegions = regionsOf(this[AK.breakingRegions]) ?: d.breakingRegions,
        alertWords = lines(this[AK.alertWords]),
        sensitivity = enumOr(this[AK.sensitivity], d.sensitivity),
        muted = lines(this[AK.muted]),
        saved = decode(this[AK.saved]),
        read = lines(this[AK.read]),
        notified = lines(this[AK.notified]),
        askedNotif = this[AK.askedNotif] ?: false,
        digest = this[AK.digest] ?: d.digest,
        digestTimes = this[AK.digestTimes]?.split(',')?.mapNotNull { it.toIntOrNull() }?.sorted() ?: d.digestTimes,
        digestRegion = Region.entries.find { it.name == this[AK.digestRegion] },
        lastDigestAt = this[AK.lastDigestAt] ?: 0L,
        digestSeen = lines(this[AK.digestSeen]),
    )
}

private fun MutablePreferences.putApp(s: AppSettings) {
    this[AK.home] = s.home.name
    this[AK.regions] = s.regions.joinToString(",") { it.name }
    this[AK.topics] = s.topics.joinToString("\n")
    this[AK.theme] = s.theme.name
    this[AK.openInApp] = s.openInApp
    this[AK.breaking] = s.breaking
    this[AK.breakingRegions] = s.breakingRegions.joinToString(",") { it.name }
    this[AK.alertWords] = s.alertWords.joinToString("\n")
    this[AK.sensitivity] = s.sensitivity.name
    this[AK.muted] = s.muted.joinToString("\n")
    this[AK.saved] = encode(s.saved)
    this[AK.read] = s.read.takeLast(300).joinToString("\n")
    this[AK.notified] = s.notified.takeLast(300).joinToString("\n")
    this[AK.askedNotif] = s.askedNotif
    this[AK.digest] = s.digest
    this[AK.digestTimes] = s.digestTimes.sorted().joinToString(",")
    this[AK.digestRegion] = s.digestRegion?.name.orEmpty()
    this[AK.lastDigestAt] = s.lastDigestAt
    this[AK.digestSeen] = s.digestSeen.takeLast(100).joinToString("\n")
}

/** Reads the latest settings, changes them and saves, in one step. */
suspend fun Context.editApp(change: (AppSettings) -> AppSettings) {
    appStore.edit { p -> p.putApp(change(p.appSettings())) }
}
