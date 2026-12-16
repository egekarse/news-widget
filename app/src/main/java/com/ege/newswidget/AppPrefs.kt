package com.ege.newswidget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

val Context.appStore by preferencesDataStore("app")

enum class AppThemeMode(val label: String) {
    WALLPAPER("Wallpaper colors"), LIGHT("Light"), DARK("Dark"), BLACK("Black"),
}

data class AppSettings(
    val regions: List<Region> = listOf(Region.WORLD, Region.TURKIYE, Region.SPAIN),
    val topics: List<String> = listOf("TOP", "WORLD", "BUSINESS", "TECHNOLOGY", "SCIENCE", "HEALTH", "SPORTS", "ENTERTAINMENT"),
    val theme: AppThemeMode = AppThemeMode.WALLPAPER,
    val openInApp: Boolean = true,
)

private object AK {
    val regions = stringPreferencesKey("regions")
    val topics = stringPreferencesKey("topics")
    val theme = stringPreferencesKey("theme")
    val openInApp = booleanPreferencesKey("open_in_app")
}

fun Preferences.appSettings(): AppSettings {
    val d = AppSettings()
    return AppSettings(
        regions = regionsOf(this[AK.regions]) ?: d.regions,
        topics = topicsOf(this[AK.topics]) ?: d.topics,
        theme = enumOr(this[AK.theme], d.theme),
        openInApp = this[AK.openInApp] ?: d.openInApp,
    )
}

suspend fun Context.saveAppSettings(s: AppSettings) {
    appStore.edit { p ->
        p[AK.regions] = s.regions.joinToString(",") { it.name }
        p[AK.topics] = s.topics.joinToString("\n")
        p[AK.theme] = s.theme.name
        p[AK.openInApp] = s.openInApp
    }
}
