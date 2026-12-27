package com.ege.newswidget

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.work.WorkManager
import kotlinx.coroutines.flow.first

/**
 * One-time steps after updating to the shared design (docs: gozet/ortak-tasarim/OLCULER.md). Old values are never
 * deleted from the account; they are only no longer read, so an older second phone keeps working.
 */
internal object SharedDesign {
    private val done = booleanPreferencesKey("shared_design_v1")

    /**
     * A setup finished on this version needs none of the steps: without this, an install with no country stored
     * reads as an old one that had World and gets the World category it never picked.
     */
    suspend fun skipForNewSetup(context: Context) { context.appStore.edit { it[done] = true } }

    suspend fun migrate(context: Context) {
        // The daily download is gone: saved stories download themselves. Its job stops and its list empties; texts
        // that aren't saved go with the usual three-day cleanup.
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork("offline") // the old three-hour job
        wm.cancelUniqueWork("daily_text")
        val prefs = context.appStore.data.first()
        if (prefs[done] == true) return
        // Countries are gone: someone who read Northern Cyprus keeps it as the KKTC category.
        val hadKktc = prefs[stringPreferencesKey("regions")].orEmpty().split(',').any { it == Region.KKTC.name }
        // Writing the settings once also keeps a World country choice as the World category for good.
        context.editApp { if (!hadKktc || KKTC_TOPIC in it.topics) it else it.copy(topics = it.topics + KKTC_TOPIC) }
        context.appStore.edit {
            it.remove(stringPreferencesKey("downloaded_daily"))
            it[done] = true
        }
    }
}
