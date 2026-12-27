package com.ege.newswidget

import android.app.Notification
import android.content.Context
import android.os.Build
import java.util.Locale

/**
 * The one notification format (Ege, Dec 27; davranis.md, 22): the kind as the title (Son dakika, Öne çıkan,
 * Günün Özeti, or a followed story's own word), the whole headline as the text, the time, and no outlet. "Gözet"
 * stands in small grey beside the title only where the system doesn't already write the app's name.
 */
internal object NoticeFormat {
    private val tr = Locale.forLanguageTag("tr")

    /** "deprem" → "Deprem", "izmir" → "İzmir": the first letter by Turkish rules, the rest as written. */
    fun wordTitle(word: String): String = word.trim().trim('"').let { w ->
        if (w.isEmpty()) w else w.substring(0, 1).uppercase(tr) + w.substring(1)
    }

    /** The followed word that the story's headline matches, the lead headline first. */
    fun matchedWord(story: List<Article>, words: List<String>): String? =
        story.firstNotNullOfOrNull { a -> words.firstOrNull { Breaking.follows(a.title, it) } }

    /** Whether the system writes the app's name on the notification itself (stock Android 7 and later). */
    fun systemNamesApp(): Boolean = forceBrand?.not() ?: BRAND_BY_SYSTEM

    /** Debug builds only: the emulator check posts both ways to compare. */
    @Volatile var forceBrand: Boolean? = null
}

/** Set by the emulator check of Dec 27: true when the stock shade already shows "Gözet" in the header. */
private const val BRAND_BY_SYSTEM = true

internal fun Notification.Builder.brand(context: Context): Notification.Builder =
    if (NoticeFormat.systemNamesApp() && Build.VERSION.SDK_INT >= 24) this else setSubText(context.getString(R.string.app_name))
