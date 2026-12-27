package com.ege.newswidget

import java.util.Calendar

/**
 * A chosen category also brings its notifications (Ege, Dec 27: "ben aynı şekilde oyun kategorisini seçiyorsam o
 * kategori bildirimlerini de aynı şekilde almalıyım"): the category's big stories go out as "Takip ettiklerim", titled
 * with the category's name. There is no setting for it; a category that isn't chosen sends nothing.
 *
 * A story belongs to a category when the category's own Google feed carries it. How big it is comes from how many
 * outlets carry it, there and in the outlets already downloaded for breaking news, so a check costs one download.
 */
internal object TopicAlerts {
    /** At most this many a day, whatever number of categories is chosen. */
    internal const val PER_DAY = 4
    /** From one category: two for a reader with one or two, one for a reader with more, so no category uses up the day. */
    internal fun perTopic(chosen: Int) = if (chosen <= 2) 2 else 1
    private const val GAP = 90 * 60_000L
    private const val AFTER_OTHERS = 15 * 60_000L
    /** Each category is read about once an hour, and one background check reads at most this many. */
    internal const val AT_ONCE = 3
    private const val EVERY = 55 * 60_000L
    private const val WINDOW = 12 * 3_600_000L
    private const val FRESH = 3 * 3_600_000L

    /**
     * The outlets a story needs. Subjects every outlet writes about all day need the most; subjects few outlets
     * write about need three, so choosing Oyun or Bilim brings something too.
     */
    private val busy = setOf("NATION", "SPORTS", "s:politics", "s:economy")
    private val quiet = setOf("TECHNOLOGY", "SCIENCE", "HEALTH", "s:gaming", "s:startups", "s:travel", "s:marketing", "s:climate")
    internal fun outlets(topic: String) = when (topic) { in busy -> 6; in quiet -> 3; else -> 4 }

    /** The chosen categories. Gündem, Son Dakika, Bana Özel, the reader's own outlets and words are no category choice. */
    internal fun chosen(topics: List<String>): List<Topic> = topics.distinct()
        .filterNot { it == "TOP" || it == LATEST || it == ForYou.ID || it == MINE_TOPIC }
        .mapNotNull { id -> PRESET_TOPICS.find { it.id == id } }

    /** Whether one may go out now: [sent] holds "time|category" of the last days, [others] when any other notification went out. */
    internal fun due(sent: List<String>, now: Calendar, quietNights: Boolean, others: List<Long> = emptyList()): Boolean {
        val hour = now.get(Calendar.HOUR_OF_DAY)
        return !(quietNights && (hour >= 23 || hour < 7)) && today(sent, now).size < PER_DAY &&
            sent.none { now.timeInMillis - time(it) in 0 until GAP } && others.none { now.timeInMillis - it in 0 until AFTER_OTHERS }
    }
    private fun time(entry: String) = entry.substringBefore('|').toLongOrNull() ?: 0L
    private fun today(sent: List<String>, now: Calendar): List<String> {
        val midnight = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return sent.filter { time(it) >= midnight }
    }

    /** Whether this category may still send today. */
    internal fun open(topic: String, chosen: Int, sent: List<String>, now: Calendar) =
        today(sent, now).count { it.substringAfter('|') == topic } < perTopic(chosen)

    /** The categories to read in this check: those that may still send today, the longest unread first. */
    internal fun next(topics: List<Topic>, sent: List<String>, read: Map<String, Long>, now: Calendar): List<Topic> {
        return topics.filter { t -> open(t.id, topics.size, sent, now) && now.timeInMillis - (read[t.id] ?: 0L) !in 0 until EVERY }
            .sortedBy { read[it.id] ?: 0L }.take(AT_ONCE)
    }

    /**
     * The biggest story among [feeds] (each category's own headlines) that no notification has carried yet, with the
     * category it goes out under. [national] are the headlines the breaking check has just downloaded.
     */
    internal fun pick(feeds: Map<Topic, List<Article>>, national: List<Article>, s: AppSettings, now: Long,
                      preferences: NotificationPreferences = NotificationPreferences.NONE, language: String = "tr"): Pair<Topic, Digest.Entry>? =
        feeds.mapNotNull { (topic, list) ->
            val own = list.filter { now - it.time in 0..WINDOW && !guide.containsMatchIn(Breaking.norm(it.title)) }
            if (own.isEmpty()) return@mapNotNull null
            val links = own.mapTo(HashSet()) { it.link }
            // The section feeds list a story once and are sorted by Google; a word search also finds stray stories,
            // so there at least half of the story's headlines, or three outlets, have to come from it.
            fun belongs(e: Digest.Entry): Boolean {
                val mine = e.related.filter { it.link in links }
                return if (topic.section != null) mine.isNotEmpty() else Gundem.sourceCount(mine).let { it >= 3 || it * 2 >= Gundem.sourceCount(e.related) }
            }
            val pool = (own + national.filter { now - it.time in 0..WINDOW }).distinctBy { it.link }
            Digest.choose(pool, s, now, preferences, language = language, limit = 40)
                .filter { e -> e.related.any { it.link in links } && belongs(e) && fits(topic, e) }
                .map { it to Gundem.sourceCount(it.related) }
                .filter { (e, n) -> n >= outlets(topic.id) && e.related.any { now - it.time in 0..FRESH } && preferences.allows(e.related, s) }
                .maxByOrNull { it.second }?.let { (e, n) -> Triple(topic, e, n.toFloat() / outlets(topic.id)) }
        }.maxByOrNull { it.third }?.let { it.first to it.second }

    /** A car crash is found by the word "otomobil" but is no car news, and a small accident is big news nowhere. */
    private fun fits(topic: Topic, e: Digest.Entry) = !Digest.weakIncident(e) && !Digest.routine(e) && named(topic, e) &&
        !(topic.id in crashes && Digest.incident(e.line))
    private val crashes = setOf("s:cars", "s:logistics", "s:travel")
    // Lists, guides and price pages are looked up, not notified.
    private val guide = turkishRegex("""tam liste|listesi|takvimi|ne zaman|nasıl|rehberi|en iyi(?:leri)?(?!\p{L})|kaç (?:tl|lira|para)|fiyatları""")
    // Google's word search also reads the story's text: "iklim" finds everything the ministry of that name does.
    private val subject = mapOf(
        "s:climate" to turkishRegex("""iklim(?! değişikliği bakan)|çevre(?!,)|kurak|su stresi|emisyon|karbon|ısınma|sıcaklık|buzul|climate|carbon|emission|drought"""),
        "s:ai" to turkishRegex("""yapay zek|robot|chatgpt|openai|gemini|claude|artificial intelligence|(?<!\p{L})ai(?!\p{L})"""),
    )
    private fun named(topic: Topic, e: Digest.Entry) = (subject[topic.id] ?: TopicFilter.words[topic.id])?.let { w ->
        e.related.count { w.containsMatchIn(it.title) } * 2 >= e.related.size } ?: true
}
