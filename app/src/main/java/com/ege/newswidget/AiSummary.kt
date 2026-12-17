package com.ege.newswidget

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Short summaries written by Gemini through Pulse's own Firebase project, on the no-cost plan.
 *
 * The free allowance is shared by everyone who uses Pulse, so each story is summarised once:
 * the result goes into a shared store (Firestore "summaries", keyed by a hash of the story's
 * address) and every other phone reads it from there. Only the public article text goes to
 * Gemini, never anything about the user. When the service isn't set up or the day's allowance
 * runs out, callers fall back to picking the most informative sentence themselves.
 */
object AiSummary {
    private const val MODEL = "gemini-3.5-flash-lite"
    private val model by lazy { Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(MODEL) }
    private val cache = ConcurrentHashMap<String, String>()
    @Volatile var enabled = true
    /** After the allowance runs out, wait before asking again instead of failing every request. */
    @Volatile private var pausedUntil = 0L

    private fun lang(text: String) = when (Voice.localeOf(text).language) {
        "tr" -> "Turkish"; "es" -> "Spanish"; "de" -> "German"; "fr" -> "French"; "it" -> "Italian"; else -> "English"
    }

    /** The same story gets the same key on every phone: no scheme, www, fragment or tracking tags. */
    fun key(kind: String, link: String): String {
        var u = link.trim().substringBefore('#').replace(Regex("^https?://(www\\.)?", RegexOption.IGNORE_CASE), "")
        val host = u.substringBefore('/').lowercase()
        u = host + u.removePrefix(u.substringBefore('/'))
        if (host == "news.google.com") u = u.substringBefore('?')
        else if ('?' in u) {
            val keep = u.substringAfter('?').split('&').filterNot { it.startsWith("utm_") || it.startsWith("oc=") || it.isBlank() }
            u = u.substringBefore('?') + if (keep.isEmpty()) "" else "?" + keep.joinToString("&")
        }
        val hex = MessageDigest.getInstance("SHA-256").digest(u.trimEnd('/').toByteArray()).joinToString("") { "%02x".format(it) }
        return hex.take(32) + "_" + kind
    }

    private fun store() = FirebaseFirestore.getInstance().collection("summaries")

    private suspend fun shared(id: String): String? = withTimeoutOrNull(4_000) {
        runCatching { store().document(id).get().await().getString("t") }.getOrNull()
    }

    /** Saves a new summary for everyone. Needs a (silent, anonymous) sign-in; skipped if that isn't on. */
    private suspend fun share(id: String, text: String) {
        withTimeoutOrNull(6_000) {
            val auth = FirebaseAuth.getInstance()
            val data = mapOf("t" to text.take(700), "at" to FieldValue.serverTimestamp())
            val first = runCatching {
                if (auth.currentUser == null) auth.signInAnonymously().await()
                store().document(id).set(data).await()
            }
            // The project deletes anonymous accounts after 30 days; then this phone just gets a new one.
            // Nothing is kept on an anonymous account, so nothing is lost.
            if (first.isFailure && auth.currentUser?.isAnonymous == true) runCatching {
                val alive = runCatching { auth.currentUser?.reload()?.await() }.isSuccess
                if (!alive) {
                    auth.signOut()
                    auth.signInAnonymously().await()
                    store().document(id).set(data).await()
                }
            }
        }
    }

    private suspend fun generate(prompt: String): String? {
        if (System.currentTimeMillis() < pausedUntil) return null
        return withTimeoutOrNull(20_000) {
            runCatching { model.generateContent(prompt).text }.onFailure { e ->
                val m = (e.message ?: "") + " " + e.javaClass.simpleName
                if (Regex("429|quota|exhaust|rate", RegexOption.IGNORE_CASE).containsMatchIn(m)) {
                    pausedUntil = System.currentTimeMillis() + 60 * 60_000L
                }
            }.getOrNull()
        }
    }

    private fun clean(s: String?) = s?.trim()?.removeSurrounding("\"")?.trim()?.takeIf { it.length >= 20 }

    private suspend fun ask(id: String, prompt: String): String? {
        if (!enabled) return null
        cache[id]?.let { return it }
        shared(id)?.let { cache[id] = it; return it }
        val out = clean(generate(prompt)) ?: return null
        cache[id] = out
        share(id, out)
        return out
    }

    /** Two or three sentences with the story's key facts, for the top of an article. */
    suspend fun article(link: String, title: String, text: String): String? {
        if (text.length < 400) return null
        return ask(
            key("a", link),
            "Summarize this news article in ${lang(text)} in 2 or 3 short sentences. State the key facts: who, what, " +
                "the numbers, dates and decisions. No introduction, no opinion, nothing that isn't in the article.\n\n" +
                "Headline: $title\n\nArticle:\n${text.take(6000)}",
        )
    }

    private fun oneLinePrompt(lang: String) =
        "one sentence in $lang, at most 110 characters, that tells the news with its key detail (the number, name, " +
            "place or decision), so a reader learns the news without opening it. No clickbait, no question, no " +
            "quotation marks, no source name. Only facts from the text."

    /**
     * One sentence that is the news itself with its key detail, for a notification: "2027 için asgari
     * ücret 38.000 lira oldu", not "Asgari ücret açıklandı".
     */
    suspend fun oneLine(link: String, title: String, text: String): String? = ask(
        key("o", link),
        "Write " + oneLinePrompt(lang(title + " " + text)) + "\n\nHeadline: $title\n\nText:\n${text.take(3000)}",
    )

    data class Item(val link: String, val title: String, val text: String)

    /** One-line gists for several stories with a single request (the digest), reusing any already made. */
    suspend fun oneLines(items: List<Item>): List<String?> {
        if (!enabled || items.isEmpty()) return items.map { null }
        val ids = items.map { key("o", it.link) }
        val out = ids.map { id -> cache[id] ?: shared(id)?.also { cache[id] = it } }.toMutableList()
        val missing = items.indices.filter { out[it] == null }
        if (missing.isEmpty()) return out
        if (missing.size == 1) {
            val i = missing[0]
            out[i] = oneLine(items[i].link, items[i].title, items[i].text)
            return out
        }
        val prompt = buildString {
            append("For each numbered news story below, write " + oneLinePrompt("the story's own language") + "\n")
            append("Answer with only a JSON array of ${missing.size} strings, in the same order.\n")
            missing.forEachIndexed { n, i ->
                append("\n${n + 1}. Headline: ${items[i].title}\nText:\n${items[i].text.take(2000)}\n")
            }
        }
        val raw = generate(prompt) ?: return out
        val arr = runCatching { JSONArray(raw.substring(raw.indexOf('['), raw.lastIndexOf(']') + 1)) }.getOrNull() ?: return out
        missing.forEachIndexed { n, i ->
            val s = clean(arr.optString(n, ""))?.takeIf { it.length <= 160 } ?: return@forEachIndexed
            out[i] = s; cache[ids[i]] = s; share(ids[i], s)
        }
        return out
    }
}
