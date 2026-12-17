package com.ege.newswidget

/** Picks the day's important stories for Gündem. */
object Gundem {
    private val FILLER = Regex(
        "(kılavuz|tercih (işlemleri|ekranı|nasıl)|nasıl (yapılır|başvurulur|alınır|izlenir)|ne zaman (açıklanacak|yatacak|başlıyor|bitiyor)|" +
            "saat kaçta|hangi kanalda|canlı izle|şifresiz|burç|namaz vakt|ezan vakt|imsakiye|iftar vakt|sahur vakt|çekiliş sonuç|" +
            "milli piyango|şans topu|sayısal loto|on numara|süper loto|nöbetçi eczane|elektrik kesinti|su kesinti|kimdir|kaç yaşında|" +
            "nereli|evli mi|yeni bölüm|fragman|reyting|ne demek|anlamı ne|tarifi|puan durumu|başvuru şart|açıklandı mı|maç özeti|" +
            "hangi gün|tatil mi|okullar tatil|güncel liste|altın fiyatları|döviz kurları|bugün hava nasıl|izle\\b|bedava)",
        RegexOption.IGNORE_CASE,
    )
    private val QUESTION = Regex("\\b(mi|mı|mu|mü|nedir|kimdir|nerede|kaç)\\b[^.!]*\\?\\s*$", RegexOption.IGNORE_CASE)
    private val SEO_TAIL = Regex("son dakika\\W*$|\\|\\|", RegexOption.IGNORE_CASE)

    /** Search bait and service pieces rather than news. */
    fun filler(title: String): Boolean {
        val letters = title.filter { it.isLetter() }
        val shouting = letters.length > 14 && letters.count { it.isUpperCase() } > letters.length * 0.6
        return shouting || FILLER.containsMatchIn(title) || QUESTION.containsMatchIn(title) || SEO_TAIL.containsMatchIn(title)
    }

    /** Google's own top block, shown first while the outlets load: no showbiz or sports. */
    fun light(t: List<Article>) = t.filter { Classify.of(it) == null }.take(15)

    fun rank(t: List<Article>, o: List<Article>): List<Article> {
        class Story(val a: Article, val same: List<Article>, val score: Float)
        val used = HashSet<String>()
        val stories = mutableListOf<Story>()
        t.forEachIndexed { i, a ->
            if (a.link in used) return@forEachIndexed
            val same = o.filter { it.link !in used && Breaking.sameStory(a, it) }
            used += a.link; used += same.map { it.link }
            val outlets = (same.map { it.source } + a.source).distinct().size
            val kind = Classify.of(a)
            // Lower down Google's list are its section picks (tech, showbiz, sport): kept only with wide coverage.
            if (kind != null && outlets < 4) return@forEachIndexed
            if (i >= 12 && outlets < 2) return@forEachIndexed
            stories += Story(a, same, outlets * 1.5f + maxOf(0, 14 - i) * 0.4f)
        }
        // Big stories Google hasn't put up yet: three or more of the country's outlets on it.
        for (g in Breaking.cluster(o.filter { it.link !in used })) {
            val outlets = g.map { it.source }.distinct().size
            if (outlets >= 3 && Classify.of(g.first()) == null) stories += Story(g.first(), g.drop(1), outlets * 1.5f)
        }
        return stories.sortedByDescending { it.score }.take(30).flatMap { st -> listOf(st.a) + st.same.distinctBy { it.source }.take(4) }
    }
}
