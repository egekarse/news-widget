package com.ege.newswidget

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.*
import org.junit.Test

/** The KKTC category was removed (Ege, Dec 28: "Kktc kategorisini silelim gerek yok gibi"). */
class KktcRemovedTest {
    @Test fun noLongerOfferedAnywhere() {
        assertNull(topicOf(KKTC_TOPIC))
        assertTrue(KKTC_TOPIC !in welcomeIds)
        assertTrue(KKTC_TOPIC !in TRADE_FEEDS)
        assertTrue(TopicAlerts.chosen(listOf("TOP", KKTC_TOPIC)).isEmpty())
    }

    @Test fun aStoredPickGoesQuietlyAndOthersStay() {
        val prefs = mutablePreferencesOf(booleanPreferencesKey("onboarded") to true, booleanPreferencesKey("shared_design_v1") to true,
            stringPreferencesKey("topics") to "TOP\n$LATEST\n$KKTC_TOPIC\nSPORTS\nk:KKTC")
        assertEquals(listOf("TOP", LATEST, "SPORTS", "k:KKTC"), prefs.appSettings().topics)
    }

    @Test fun anOnlyPickReadsAsNothingPicked() {
        val only = mutablePreferencesOf(booleanPreferencesKey("onboarded") to true, booleanPreferencesKey("shared_design_v1") to true,
            stringPreferencesKey("topics") to KKTC_TOPIC)
        assertTrue(only.appSettings().topics.none { it in welcomeIds })
        assertTrue(TopicAlerts.chosen(only.appSettings().topics).isEmpty())
    }

    @Test fun syncCanNotBringItBack() {
        assertEquals("TOP\nSPORTS", Account.synced("topics", "TOP\n$KKTC_TOPIC\nSPORTS"))
        assertEquals("x", Account.synced("theme", "x"))
    }
}
