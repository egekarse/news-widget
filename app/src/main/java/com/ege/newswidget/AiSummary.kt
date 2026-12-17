package com.ege.newswidget

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Short summaries written by Gemini through Pulse's own Firebase project, on the no-cost plan.
 * When the service isn't set up or its free daily allowance runs out, callers fall back to
 * picking the most informative sentence themselves.
 */
object AiSummary {
    private const val MODEL = "gemini-3.5-flash-lite"
    private val model by lazy { Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(MODEL) }
    private val cache = ConcurrentHashMap<String, String>()
    @Volatile var enabled = true

    private fun lang(text: String) = when (Voice.localeOf(text).language) {
        "tr" -> "Turkish"; "es" -> "Spanish"; "de" -> "German"; "fr" -> "French"; "it" -> "Italian"; else -> "English"
    }

    private suspend fun ask(key: String, prompt: String): String? {
        if (!enabled) return null
        cache[key]?.let { return it }
        val out = withTimeoutOrNull(15_000) {
            runCatching { model.generateContent(prompt).text }.getOrNull()
        }?.trim()?.removeSurrounding("\"")?.takeIf { it.length >= 20 }
        out?.let { cache[key] = it }
        return out
    }

    /** Two or three sentences with the story's key facts, for the top of an article. */
    suspend fun article(link: String, title: String, text: String): String? {
        if (text.length < 400) return null
        return ask(
            "a:$link",
            "Summarize this news article in ${lang(text)} in 2 or 3 short sentences. State the key facts: who, what, " +
                "the numbers, dates and decisions. No introduction, no opinion, nothing that isn't in the article.\n\n" +
                "Headline: $title\n\nArticle:\n${text.take(6000)}",
        )
    }

    /**
     * One sentence that is the news itself with its key detail, for a notification: "2027 için asgari
     * ücret 38.000 lira oldu", not "Asgari ücret açıklandı".
     */
    suspend fun oneLine(link: String, title: String, text: String): String? = ask(
        "o:$link",
        "Write one sentence in ${lang(title + " " + text)}, at most 110 characters, that tells this news with its key " +
            "detail (the number, name, place or decision), so a reader learns the news without opening it. " +
            "No clickbait, no question, no quotation marks, no source name. Only facts from the text.\n\n" +
            "Headline: $title\n\nText:\n${text.take(3000)}",
    )
}
