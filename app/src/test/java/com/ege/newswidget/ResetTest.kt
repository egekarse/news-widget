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
        // No countries in the shared design: everyone reads Türkiye, the old choices stay stored and unread.
        assertEquals(Region.TURKIYE, s.home)
        assertEquals(listOf(Region.TURKIYE), s.tabs())
        assertEquals(listOf("TOP", WORLD_TOPIC), s.topics)
        assertEquals(listOf(Region.TURKIYE), s.breakingRegions)
        assertEquals(null, s.digestRegion)
        assertEquals("WORLD,FRANCE", prefs[stringPreferencesKey("regions")])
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
        // A widget that showed France shows Türkiye now.
        assertEquals(listOf(Region.TURKIYE, Region.WORLD), s.sections)
        assertEquals(listOf("TOP", "HEALTH"), s.topicsFor(Region.TURKIYE))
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
    }

    @Test fun legacyTranslationDoesNotChangeSummaryLanguage() {
        val prefs = mutablePreferencesOf(booleanPreferencesKey("translate") to true,
            stringPreferencesKey("summary_language") to "ES")
        assertEquals("ES", prefs.appSettings().summaryLanguage)
        // Nothing stored and not set up yet: a new install, which starts with no category picked.
        assertEquals(personalKey(AppSettings(topics = freshTopics)), personalKey(prefs.appSettings()))
    }

    @Test fun newInstallPicksNoCategoryButAFinishedSetupKeepsItsOwn() {
        assertEquals(freshTopics, mutablePreferencesOf().appSettings().topics)
        assertTrue(mutablePreferencesOf().appSettings().topics.none { it in welcomeIds })
        val done = mutablePreferencesOf(booleanPreferencesKey("onboarded") to true)
        assertEquals(AppSettings().topics, done.appSettings().topics)
        val picked = mutablePreferencesOf(stringPreferencesKey("topics") to "TOP\nSPORTS")
        assertEquals(listOf("TOP", "SPORTS"), picked.appSettings().topics)
    }

    @Test fun appTypeIsLocalAndIndependentOfReaderAndWidget() {
        val key = stringPreferencesKey("app_text_size")
        val prefs = mutablePreferencesOf(intPreferencesKey("reader_scale") to 120, stringPreferencesKey("text_size") to "HUGE")
        ScreenClass.narrow = true
        assertEquals(AppTextSize.NORMAL, prefs.appSettings().appTextSize)
        prefs[key] = "INVALID"
        assertEquals(AppTextSize.NORMAL, prefs.appSettings().appTextSize)
        // A size chosen before the smaller type looks the same on a narrow phone (OLCULER.md, "Kayıtlı yazı boyutları").
        val moved = mapOf(TextSize.SMALL to AppTextSize.NORMAL, TextSize.NORMAL to AppTextSize.NORMAL,
            TextSize.LARGE to AppTextSize.HUGE, TextSize.HUGE to AppTextSize.MAX)
        for ((old, new) in moved) {
            prefs[key] = old.name
            val s = prefs.appSettings()
            assertEquals(new, s.appTextSize)
            // The story percentage grows only where the app size was Normal, so nothing grows twice.
            assertEquals(if (old == TextSize.NORMAL) 140 else 120, s.readerScale)
            assertEquals(TextSize.HUGE, prefs.widgetSettings().textSize)
        }
        ScreenClass.narrow = false
        prefs[key] = "LARGE"
        assertEquals(AppTextSize.LARGE, prefs.appSettings().appTextSize)
        ScreenClass.narrow = true
        // Once written, the new keys win and the old ones stay for an older second phone.
        prefs[stringPreferencesKey("app_text_size_v2")] = "SMALL"
        prefs[intPreferencesKey("reader_scale_v2")] = 100
        assertEquals(AppTextSize.SMALL, prefs.appSettings().appTextSize)
        assertEquals(100, prefs.appSettings().readerScale)
        assertEquals("s", settingTypes["app_text_size_v2"])
        assertFalse(Account.canSync("app_text_size"))
        assertFalse(Account.canSync("app_text_size_v2"))
        assertFalse(Account.canSync("reader_scale_v2"))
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
        assertEquals(freshTopics, fresh.topics)
        assertTrue(fresh.muted.isEmpty())
        assertEquals(AppSettings().openMode, fresh.openMode)
        assertFalse(fresh.readingDefault)
        assertFalse(Account.canSync("unknown_key"))
        assertEquals("i", settingTypes["reader_scale_v2"])
        assertEquals("s", settingTypes["saved"])
        assertEquals(old.saved, fresh.saved)
        assertFalse(fresh.personalize || fresh.aiSummary || fresh.breaking || fresh.digest)
        assertEquals(fresh, fresh.resetSetup())
    }
}
