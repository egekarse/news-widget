package com.ege.newswidget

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
        val ok = runCatching { t.downloadModelIfNeeded(DownloadConditions.Builder().requireWifi().build()).await() }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.isSuccess
        if (ok) ready += lang else failedAt[lang] = System.currentTimeMillis()
        if (ok) t else null
    }

    private val numbers = Regex("""\d+(?:[.,]\d+)*""")
    private fun figures(text: String) = numbers.findAll(text).map { it.value.filter(Char::isDigit) }.sorted().toList()

    suspend fun headline(a: Article): String {
        val source = language(a.title) ?: language(a.title + ". " + a.summary.take(240)) ?: return a.title
        return toTurkish(a.title, source)
    }

    suspend fun toTurkish(text: String, lang: String? = null): String = withContext(Dispatchers.Default) {
        if (text.isBlank()) return@withContext text
        val l = lang ?: language(text) ?: return@withContext text
        if (l !in SUPPORTED) return@withContext text
        val key = "$l\n$text"
        synchronized(cache) { cache[key] }?.let { return@withContext it }
        val t = translator(l) ?: return@withContext text
        val translated = try {
            t.translate(text).await().trim()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext text
        }
        if (translated.isEmpty() || figures(translated) != figures(text)) return@withContext text
        synchronized(cache) { cache[key] = translated }
        translated
    }
}
