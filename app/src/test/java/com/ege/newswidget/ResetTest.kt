package com.ege.newswidget

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.*
import org.junit.Test

class ResetTest {
    @Test fun legacyWorldMovesOnceAndDoesNotReturnAfterDeselection() {
        val prefs = mutablePreferencesOf(
            stringPreferencesKey("home") to "WORLD",
            stringPreferencesKey("regions") to "WORLD,FRANCE",
            stringPreferencesKey("topics") to "TOP",
            stringPreferencesKey("breaking_regions") to "WORLD,GERMANY",
            stringPreferencesKey("digest_region") to "WORLD",
        )
        val s = prefs.appSettings()
        assertEquals(Region.FRANCE, s.home)
        assertEquals(listOf(Region.FRANCE), s.tabs())
        assertEquals(listOf("TOP", WORLD_TOPIC), s.topics)
        assertEquals(listOf(Region.GERMANY), s.breakingRegions)
        assertEquals(Region.FRANCE, s.digestRegion)
        assertFalse(s.international)
        assertFalse(Region.WORLD in COUNTRIES)
        prefs[stringPreferencesKey("home")] = "FRANCE"
        prefs[stringPreferencesKey("regions")] = "FRANCE"
        assertEquals(listOf("TOP"), prefs.appSettings().topics)
        prefs[stringPreferencesKey("regions")] = "WORLD"
        assertEquals(listOf(WORLD_TOPIC), prefs.widgetSettings().topics)
        assertEquals(listOf(Region.TURKIYE), prefs.widgetSettings().regions)
    }

    @Test fun widgetShowsOneWorldSectionAndKeepsOtherTopics() {
        val prefs = mutablePreferencesOf(
            stringPreferencesKey("regions") to "TURKIYE,WORLD,FRANCE",
            stringPreferencesKey("topics") to "TOP\nHEALTH",
        )
        val s = prefs.widgetSettings()
        assertEquals(listOf(Region.TURKIYE, Region.FRANCE, Region.WORLD), s.sections)
        assertEquals(listOf("TOP", "HEALTH"), s.topicsFor(Region.FRANCE))
        assertEquals(listOf(WORLD_TOPIC), s.topicsFor(Region.WORLD))
        prefs[stringPreferencesKey("regions")] = "WORLD"
        assertEquals(listOf(WORLD_TOPIC, "HEALTH"), prefs.widgetSettings().topics)
        assertEquals(listOf(Region.WORLD), s.copy(topics = listOf(WORLD_TOPIC)).sections)
        prefs.put(s.copy(topics = listOf("TOP")))
        assertFalse(Region.WORLD in prefs.widgetSettings().sections)
    }

    @Test fun worldOnlyIncludesForeignOutletsWhenAsked() {
        val s = AppSettings()
        assertTrue(WORLD_TOPIC in s.topics)
        assertEquals(listOf(Region.TURKIYE), s.tabs())
        assertEquals(TRADE_FEEDS.getValue(WORLD_TOPIC), Feeds.worldPublishers(false))
        assertTrue(Feeds.worldPublishers(true).containsAll(PUBLISHERS.getValue(Region.WORLD)))
        val mixed = s.copy(international = true)
        assertNotEquals(worldKey(s), worldKey(mixed))
        assertNotEquals(personalKey(s), personalKey(mixed))
        assertTrue(worldKey(mixed.copy(translate = true)).endsWith("|tr"))
    }

    @Test fun autoTranslationStartsOffAndKeepsTheSavedChoice() {
        val prefs = mutablePreferencesOf()
        assertFalse(prefs.appSettings().translate)
        val key = booleanPreferencesKey("translate")
        prefs[key] = true
        assertTrue(prefs.appSettings().translate)
        prefs[key] = false
        assertFalse(prefs.appSettings().translate)
    }

    @Test fun appTypeIsLocalAndIndependentOfReaderAndWidget() {
        val key = stringPreferencesKey("app_text_size")
        val prefs = mutablePreferencesOf(intPreferencesKey("reader_scale") to 120, stringPreferencesKey("text_size") to "HUGE")
        assertEquals(TextSize.NORMAL, prefs.appSettings().appTextSize)
        prefs[key] = "INVALID"
        assertEquals(TextSize.NORMAL, prefs.appSettings().appTextSize)
        for (size in TextSize.entries) {
            prefs[key] = size.name
            val s = prefs.appSettings()
            assertEquals(size, s.appTextSize)
            assertEquals(120, s.readerScale)
            assertEquals(TextSize.HUGE, prefs.widgetSettings().textSize)
        }
        assertEquals("s", settingTypes["app_text_size"])
        assertFalse(Account.canSync("app_text_size"))
    }

    @Test fun homeIsFirstAndNeverDuplicated() {
        val s = AppSettings(home = Region.USA, regions = listOf(Region.WORLD, Region.USA, Region.WORLD))
        assertEquals(listOf(Region.USA), s.tabs())
    }

    @Test fun setupIsLocalAndResetPreservesPrivateChoices() {
        val old = AppSettings(onboarded = true, topics = listOf("SPORTS"), muted = listOf("test"),
            saved = listOf(Article("Test", "https://example.org", "Test", 123L)),
            openMode = OpenMode.READER, readingDefault = true, personalize = false, aiSummary = false, breaking = false, digest = false)
        val fresh = old.resetSetup()
        assertFalse(Account.canSync("onboarded"))
        assertFalse(fresh.onboarded)
        assertEquals(AppSettings().topics, fresh.topics)
        assertTrue(fresh.muted.isEmpty())
        assertEquals(AppSettings().openMode, fresh.openMode)
        assertFalse(fresh.readingDefault)
        assertFalse(Account.canSync("unknown_key"))
        assertEquals("i", settingTypes["reader_scale"])
        assertEquals("s", settingTypes["saved"])
        assertEquals(old.saved, fresh.saved)
        assertFalse(fresh.personalize || fresh.aiSummary || fresh.breaking || fresh.digest)
        assertEquals(fresh, fresh.resetSetup())
    }
}
