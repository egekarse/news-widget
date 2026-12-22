package com.ege.newswidget

import java.util.Locale

/**
 * Free fallback when Gemini's daily allowance runs out: the story's own most informative sentences,
 * kept in their original order. No network, no model; nothing is rewritten or translated.
 */
internal object LocalSummary {
    private val split = Regex("(?<=[.!?…])\\s+(?=[\\p{Lu}0-9\"“‘'])")
    private val skip = Regex(
        "^(ve |ancak |bunun |böylece |ayrıca |dolayısıyla |o ise |öte yandan |and |but |also |meanwhile )|https?://|" +
            "devamı|tıkla|abone ol|sponsorlu|reklam|haberimizde|fotoğraf:|kaynak:|©|click here|subscribe|read more",
        RegexOption.IGNORE_CASE,
    )
    private val token = Regex("[\\p{L}\\p{N}]+")
    private val digit = Regex("\\d")
    private val stop = setOf(
        "bir", "ile", "için", "olan", "olarak", "daha", "gibi", "kadar", "sonra", "önce", "ama", "veya", "çok", "her",
        "şey", "bu", "şu", "da", "de", "ki", "mi", "ne", "en", "the", "and", "for", "that", "with", "was", "were",
        "are", "has", "have", "from", "this", "said", "will", "his", "her", "its", "but", "not", "who",
    )
    private val tr = Locale.forLanguageTag("tr")

    private fun words(s: String) = token.findAll(s.lowercase(tr)).map { it.value }
        .filter { it.length > 2 && it !in stop }.map { it.take(6) }.toList()

    /** Bullet lines ("• …") or null when the text is too short to pick from. */
    fun of(title: String, paragraphs: List<String>, count: Int = 4): String? {
        val sentences = paragraphs.flatMap { split.split(it.trim()) }.map { it.trim() }.filter {
            it.length in 40..320 && it.last() in ".!?\"”’" && (it.first().isUpperCase() || it.first().isDigit()) &&
                !skip.containsMatchIn(it)
        }.distinct().take(40)
        if (sentences.size < 3) return null
        val bags = sentences.map(::words)
        val frequency = bags.flatMap { it.distinct() }.groupingBy { it }.eachCount()
        val titleWords = words(title).toSet()
        val scores = bags.mapIndexed { i, bag ->
            val common = if (bag.isEmpty()) 0.0 else bag.sumOf { (frequency[it] ?: 1) - 1.0 } / bag.size
            val headline = if (titleWords.isEmpty()) 0.0 else 2.0 * bag.distinct().count { it in titleWords } / titleWords.size
            val position = if (i == 0) 1.5 else 1.0 / (1 + i)
            val figures = if (digit.containsMatchIn(sentences[i])) 0.3 else 0.0
            common + headline + position + figures
        }
        val picked = scores.indices.sortedByDescending { scores[it] }.take(count.coerceIn(3, 5)).sorted()
        return picked.joinToString("\n") { "• " + sentences[it] }
    }
}
