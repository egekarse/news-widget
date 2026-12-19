package com.ege.newswidget

/** Picks the day's important stories for Gündem. */
object Gundem {
    private val FILLER = Regex(
        "(kılavuz|tercih (işlemleri|ekranı|nasıl)|nasıl (yapılır|başvurulur|alınır|izlenir)|ne zaman (açıklanacak|yatacak|başlıyor|bitiyor)|" +
            "saat kaçta|hangi kanalda|canlı izle|şifresiz|burç|namaz vakt|ezan vakt|imsakiye|iftar vakt|sahur vakt|çekiliş sonuç|" +
            "milli piyango|şans topu|sayısal loto|on numara|süper loto|nöbetçi eczane|elektrik kesinti|su kesinti|kimdir|kaç yaşında|" +
            "nereli|evli mi|yeni bölüm|fragman|reyting|ne demek|anlamı ne|tarifi|puan durumu|başvuru şart|açıklandı mı|maç özeti|" +
            "hangi gün|tatil mi|okullar tatil|güncel liste|borsa güne|döviz fiyatları|altın fiyatları|döviz kurları|bugün hava nasıl|izle\\b|bedava)",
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

    private val bait = Regex("inanamayacaksınız|şoke etti|herkes bunu konuşuyor|bakın (ne|kim)|bunu (yapan|duyan)|işte (o|detaylar)|ortalık karıştı|görenler|ağızları açık|nefesler tutuldu|şok gelişme|yer yerinden|[!?]{2,}", RegexOption.IGNORE_CASE)
    private val impact = Regex("kredi kartı.*(yapılandır|düzenleme)|vergi sistemi|yaptırım paketi|faiz karar|politika faiz|merkez bankası|asgari ücret|ateşkes|sıkıyönetim|seçim sonuç|olağanüstü hal|tahliye kararı|tsunami|[5-9][,.][0-9] büyüklüğünde deprem|meclis.*kabul edildi|salgın ilan", RegexOption.IGNORE_CASE)

    private val urgent = Regex("deprem.*[5-9][,.][0-9]|acil tahliye|tsunami|darbe girişimi|hava sahası kapatıldı|savaş ilan|afet bölgesi|seferberlik|terör saldırısı|patlama meydana geldi|ceasefire|evacuation order|state of emergency", RegexOption.IGNORE_CASE)
    // Distinguish a decision with public consequences from a headline that just mentions the topic.
    private val decision = Regex(
        """(?:hava sahası|gemi trafiği|deniz trafiği|sınır kapı).{0,40}(?:kapat|kapan|durdur|yeniden aç)|""" +
            """(?:zorunluluğu|zorunluluk|düzenleme|yasası|kanunu|yönetmeliği|yasağı) (?:geldi|ertelendi|kaldırıldı|kabul edildi|yürürlüğe girdi)|""" +
            """(?:faizi|faiz oranı).{0,32}(?:sabit tut|indirdi|artırdı|düşürdü)|""" +
            """(?:asgari ücret|emekli maaş).{0,40}(?:lira oldu|liraya yüksel|zam yapıldı)|""" +
            """ateşkes (?:ilan edildi|sağlandı|başladı|yürürlüğe girdi)|tahliye emri|salgın ilan|geniş çaplı saldırı|""" +
            """airspace closed|interest rates? (?:cut|raised|held)|ceasefire agreed|evacuation order""",
        RegexOption.IGNORE_CASE,
    )
    internal fun publicOutcome(title: String) = urgent.containsMatchIn(title) || decision.containsMatchIn(title)
    fun highImpact(title: String) = impact.containsMatchIn(title) || publicOutcome(title)

    private val indirect = Regex(
        """(?:detayları(?:nı)?|ayrıntıları(?:nı)?|perde arkasını|toplantıyı|görüşmeyi) (?:paylaştı|anlattı|açıkladı)[.!…]*$|""" +
            """(?:gördü|beğendi).{0,60}dan istedi[.!…]*$|(?:tarihi belli oldu|ortak çağrı|geri sayım başladı)[.!…]*$""",
        RegexOption.IGNORE_CASE,
    )

    fun vague(title: String) = title.length > 110 || bait.containsMatchIn(title) || indirect.containsMatchIn(title) || title.endsWith("?")

    fun light(t: List<Article>) = rank(t.take(15), emptyList()).filter { Classify.of(it) == null }.take(15)

    fun rank(t: List<Article>, o: List<Article>, now: Long = System.currentTimeMillis()): List<Article> {
        val order = t.mapIndexed { i, a -> a.link to i }.toMap()
        val pool = (t + o).distinctBy { it.link }.filter {
            it.link.isNotBlank() && !filler(it.title) &&
                (it.time == 0L || it.time in (now - 36 * 3600000L)..(now + 900000L))
        }
        fun source(a: Article) = Breaking.norm(a.source).filter { it.isLetterOrDigit() }.removeSuffix("comtr").removeSuffix("com")
        return Breaking.cluster(pool, keepAll = true).mapNotNull { group ->
            val sources = group.map(::source).filter { it.isNotEmpty() }.distinct().size
            val pos = group.minOf { order[it.link] ?: Int.MAX_VALUE }
            val headline = group.minBy { (if (vague(it.title)) 10 else 0) +
                (if (it.summary.isBlank()) 1 else 0) + (if (it.time == 0L) 1 else 0) + (if (Breaking.cleanTitle(it.title) != it.title) 2 else 0) }
            val publicInterest = highImpact(headline.title)
            val nicheStory = Classify.of(headline) != null
            if (nicheStory && sources < 4) return@mapNotNull null
            if (pos == Int.MAX_VALUE && sources < (if (publicInterest) 2 else 3)) return@mapNotNull null
            if (pos >= 12 && sources < 2 || sources < 2 && vague(headline.title)) return@mapNotNull null
            val newest = group.maxOf { it.time }
            val age = if (newest == 0L) 15f else (now - newest).coerceAtLeast(0L) / 3600000f
            // Reprints still appear as alternatives, with a smaller contribution to rank.
            val variants = group.distinctBy { Breaking.norm(Breaking.cleanTitle(it.title)) }.size
            val coverage = sources.coerceAtMost(5) * 0.7f + minOf(variants, sources, 5) * 0.5f
            val prominence = (12 - pos).coerceAtLeast(0) * 0.18f
            val niche = if (nicheStory) 3f else 0f
            val score = coverage + prominence - age * 0.14f - niche +
                (if (publicOutcome(headline.title)) 2.7f else if (publicInterest) 1.7f else 0f) - (if (vague(headline.title)) 3f else 0f)
            score to (listOf(headline) + group.sortedByDescending { it.time }).distinctBy(::source)
        }.sortedByDescending { it.first }.take(30).flatMap { it.second }
    }
}
