package com.ege.newswidget

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Foreign news in Turkish, translated on the phone by Google ML Kit. Each language's pack (about 30 MB) downloads
 * once, on Wi-Fi; until then, and when translation is off, stories stay in their own language.
 */
object Translate {
    private val translators = HashMap<String, Translator>()
    private val ready = HashSet<String>()
    private val failedAt = HashMap<String, Long>()
    private val lock = Mutex()
    private val cache = object : LinkedHashMap<String, String>(512, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>) = size > 3000
    }
    private val identifier by lazy { LanguageIdentification.getClient() }
    private val SUPPORTED = setOf("en", "es", "de", "fr", "it", "nl", "sv", "pt", "el", "ru", "ar")

    /** The language of a text, as a two-letter code, or null when unsure. */
    suspend fun language(text: String): String? = runCatching {
        identifier.identifyLanguage(text).await().takeIf { it != "und" }
    }.getOrNull()

    /** A translator from [lang] into Turkish, its pack downloaded (Wi-Fi only); null when not ready. */
    private suspend fun translator(lang: String): Translator? = lock.withLock {
        if (lang !in SUPPORTED) return null
        val src = TranslateLanguage.fromLanguageTag(lang) ?: return null
        val t = translators.getOrPut(lang) {
            Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(TranslateLanguage.TURKISH).build())
        }
        if (lang in ready) return t
        if (System.currentTimeMillis() - (failedAt[lang] ?: 0L) < 10 * 60_000L) return null
        val ok = runCatching { t.downloadModelIfNeeded(DownloadConditions.Builder().requireWifi().build()).await() }.isSuccess
        if (ok) ready += lang else failedAt[lang] = System.currentTimeMillis()
        if (ok) t else null
    }

    /** [text] in Turkish, or itself when it's Turkish already or can't be translated yet. */
    suspend fun toTurkish(text: String, lang: String? = null): String = withContext(Dispatchers.Default) {
        if (text.isBlank()) return@withContext text
        synchronized(cache) { cache[text] }?.let { return@withContext it }
        val l = lang ?: language(text) ?: return@withContext text
        if (l == "tr") return@withContext text
        val t = translator(l) ?: return@withContext text
        runCatching { t.translate(text).await() }.getOrNull()?.also { synchronized(cache) { cache[text] = it } } ?: text
    }

    /** A list's headlines and summaries in Turkish; the language is found per story, since lists mix outlets. */
    suspend fun list(ctx: Context, items: List<Article>): List<Article> = withContext(Dispatchers.Default) {
        items.map { a ->
            val lang = language(a.title + ". " + a.summary.take(200))
            if (lang == null || lang == "tr") a
            else a.copy(title = toTurkish(a.title, lang), summary = if (a.summary.isBlank()) a.summary else toTurkish(a.summary.take(600), lang))
        }
    }
}
