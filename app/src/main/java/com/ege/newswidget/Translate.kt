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
    private val translators = java.util.concurrent.ConcurrentHashMap<String, Translator>()
    private val ready = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val failedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val locks by lazy { SUPPORTED.associateWith { Mutex() } }
    private val cache = object : LinkedHashMap<String, String>(512, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>) = size > 3000
    }
    private val identifier by lazy { LanguageIdentification.getClient() }
    private val SUPPORTED = setOf("en", "es", "de", "fr", "it", "nl", "sv", "pt", "el", "ru", "ar")

    fun supports(lang: String) = lang in SUPPORTED

    /** The language of a text, as a two-letter code, or null when unsure. */
    suspend fun language(text: String): String? = runCatching {
        identifier.identifyLanguage(text).await().takeIf { it != "und" }
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()

    /** A translator from [lang] into Turkish, its pack downloaded (Wi-Fi only); null when not ready. */
    suspend fun prepare(lang: String, retry: Boolean): Boolean {
        if (retry) failedAt.remove(lang)
        return translator(lang) != null
    }

    private suspend fun translator(lang: String): Translator? = locks[lang]?.withLock {
        val src = TranslateLanguage.fromLanguageTag(lang) ?: return null
        val t = translators.getOrPut(lang) {
            Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(TranslateLanguage.TURKISH).build())
        }
        if (lang in ready) return t
        if (System.currentTimeMillis() - (failedAt[lang] ?: 0L) < 10 * 60_000L) return null
        val ok = runCatching {
            kotlinx.coroutines.withTimeoutOrNull(45_000L) {
                t.downloadModelIfNeeded(DownloadConditions.Builder().requireWifi().build()).await()
                true
            } == true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(false)
        if (ok) ready.add(lang) else failedAt[lang] = System.currentTimeMillis()
        if (ok) t else null
    }

    // Permit decimal and thousands separators to change with the language. Do not
    // turn e.g. 2.5% into 25% or silently discard a percent sign.
    private val numbers = Regex("""\d+(?:[.,]\d+)*""")
    private fun figures(text: String) = numbers.findAll(text).map { match ->
        val n = match.value
        val mark = n.indexOfLast { it == '.' || it == ',' }
        val scale = if (mark >= 0) n.length - mark - 1 else 0
        n.filter(Char::isDigit) to scale
    }.sortedWith(compareBy({ it.first }, { it.second })).toList()
    private val brandedName = Regex("""(?<![\p{L}\p{N}])[A-Z]?[a-z]+[A-Z][A-Za-z]+(?![\p{L}\p{N}])""")

    internal fun preservesDetails(original: String, candidate: String): Boolean {
        if (candidate.isBlank() || figures(candidate) != figures(original)) return false
        if (original.count { it == '%' } != candidate.count { it == '%' }) return false
        return brandedName.findAll(original).all { candidate.contains(it.value, ignoreCase = true) }
    }

    suspend fun headline(a: Article, articleLanguage: String? = null): String {
        val titleLanguage = language(a.title)
        if (titleLanguage == "tr") return a.title
        val source = articleLanguage ?: (if (a.title.length < 60 && a.summary.isNotBlank())
            language(a.title + ". " + a.summary.take(240)) else null) ?: titleLanguage ?: return a.title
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
        if (!preservesDetails(text, translated)) return@withContext text
        synchronized(cache) { cache[key] = translated }
        translated
    }
}
