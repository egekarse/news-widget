package com.ege.newswidget

/**
 * One breaking story as the server sends it to a topic. The server and the app compile this same file,
 * so both sides always agree on the format. FCM allows 2048 bytes for a topic message, keys included.
 */
internal data class PushStory(
    val id: String, val region: Region, val category: String, val sentAt: Long,
    /** How many outlets carried it when it was sent; the message itself has room for only a few. */
    val outlets: Int,
    /** Whether Google's front page had it, which the selection rules weigh. */
    val front: Boolean,
    val line: String,
    /** The headline the line comes from is first. */
    val articles: List<Article>,
) {
    fun data(): Map<String, String> {
        fun with(items: List<Article>) = linkedMapOf(
            "v" to "1", "id" to id, "r" to region.name, "c" to category, "t" to sentAt.toString(),
            "n" to outlets.toString(), "f" to if (front) "1" else "0", "l" to field(line),
            "a" to items.joinToString("\n") { "${field(it.title)}\t${field(it.link)}\t${field(it.source)}\t${it.time / 1000}" },
        )
        // Whole headlines only: a story that doesn't fit is left out, never cut.
        var kept = emptyList<Article>()
        for (a in articles) if (size(with(kept + a)) <= LIMIT) kept = kept + a else if (kept.isEmpty()) break
        return with(kept)
    }

    companion object {
        const val LIMIT = 1950
        const val FRESH = 30 * 60_000L

        fun size(data: Map<String, String>) = data.entries.sumOf { it.key.toByteArray().size + it.value.toByteArray().size }
        private fun field(s: String) = s.replace(Regex("[\\r\\n\\t]+"), " ").trim()

        /** Topics carry the country and frequency only. Words, muted outlets and categories never leave the phone. */
        fun topic(region: Region, level: Sensitivity) = "son-dakika_${region.name}_${level.name}"
        /** Phones whose owner switched the quiet nights off. Night alerts go only to them. */
        const val NIGHT = "gece-acik"

        fun quiet(hour: Int) = hour >= 23 || hour < 7

        fun parse(data: Map<String, String>): PushStory? {
            if (data["v"] != "1") return null
            val region = Region.entries.find { it.name == data["r"] } ?: return null
            val articles = data["a"].orEmpty().split('\n').mapNotNull { row ->
                val f = row.split('\t')
                val time = f.getOrNull(3)?.toLongOrNull() ?: return@mapNotNull null
                if (f[0].isBlank() || !f[1].startsWith("https://")) null else Article(f[0], f[1], f[2], time * 1000)
            }
            val line = data["l"].orEmpty()
            if (articles.isEmpty() || line.isBlank()) return null
            return PushStory(data["id"].orEmpty().ifBlank { return null }, region, data["c"].orEmpty(),
                data["t"]?.toLongOrNull() ?: return null, data["n"]?.toIntOrNull() ?: articles.size, data["f"] == "1", line, articles)
        }

        private val money = Regex("asgari ücret|maaş|enflasyon|faiz|vergi|borsa|dolar|euro|döviz|altın|akaryakıt|benzin|motorin|zam\\b|tcmb|merkez bankası")
        private val state = Regex("cumhurbaşkan|tbmm|meclis|bakan|seçim|parti|chp|mhp|erdoğan|anayasa|istifa")

        /** For category switches later on. The app does not use it yet. */
        fun category(title: String): String {
            val t = Breaking.norm(title)
            return when {
                AlertPriority.disaster(title) || "deprem" in t -> "disaster"
                money.containsMatchIn(t) -> "economy"
                state.containsMatchIn(t) -> "politics"
                else -> "general"
            }
        }
    }
}
