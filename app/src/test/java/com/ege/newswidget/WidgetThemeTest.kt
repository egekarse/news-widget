package com.ege.newswidget

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WidgetThemeTest {
    @Test fun oldWallpaperChoiceReadsAsSystemAndKeepsOpacity() {
        val prefs = mutablePreferencesOf(stringPreferencesKey("theme") to "WALLPAPER", intPreferencesKey("opacity") to 60)
        val s = prefs.widgetSettings()
        assertEquals(WidgetTheme.SYSTEM, s.theme)
        assertEquals(60, s.opacity)
    }

    @Test fun newWidgetsUseOurColours() {
        assertEquals(WidgetTheme.SYSTEM, WidgetSettings().theme)
        assertFalse(WidgetTheme.entries.any { it.name == "WALLPAPER" })
    }
}
