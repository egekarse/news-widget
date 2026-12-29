package com.ege.newswidget

/** Picks the day's important stories for Gündem. */
object Gundem {
    private val FILLER = turkishRegex(
        "(kılavuz|tercih (işlemleri|ekranı|nasıl)|nasıl (yapılır|başvurulur|alınır|izlenir)|ne zaman (açıklanacak|yatacak|başlıyor|bitiyor)|" +
            "saat kaçta|hangi kanalda|canlı izle|şifresiz|burç|namaz vakt|ezan vakt|imsakiye|iftar vakt|sahur vakt|çekiliş sonuç|" +
            "milli piyango|şans topu|sayısal loto|on numara|süper loto|nöbetçi eczane|elektrik kesinti|su kesinti|kimdir|kaç yaşında|" +
            "nereli|evli mi|yeni bölüm|fragman|reyting|ne demek|anlamı ne|tarifi|puan durumu|başvuru şart|açıklandı mı|maç özeti|" +
            "hangi gün|tatil mi|güncel liste|borsa güne|döviz fiyatları|altın fiyatları|döviz kurları|bugün hava nasıl|izle\\b|bedava)")
    private val QUESTION = turkishRegex("\\b(mi|mı|mu|mü|nedir|kimdir|nerede|kaç)\\b[^.!]*\\?\\s*$")
    private val SEO_TAIL = turkishRegex("son dakika\\W*$|\\|\\|")

    /** Search bait and service pieces rather than news. */
    fun filler(title: String): Boolean {
        var letters = 0
        var upper = 0
        for (c in title) if (c.isLetter()) {
            letters++
            if (c.isUpperCase()) upper++
        }
        val shouting = letters > 14 && upper > letters * 0.6
        if (AlertPriority.overridesFiller(title)) return false
        return shouting || FILLER.containsMatchIn(title) || QUESTION.containsMatchIn(title) || SEO_TAIL.containsMatchIn(title)
    }

    private val bait = turkishRegex("inanamayacaksınız|şoke etti|herkes bunu konuşuyor|bakın (ne|kim)|bunu (yapan|duyan)|işte (o|detaylar)|ortalık karıştı|görenler|ağızları açık|nefesler tutuldu|şok gelişme|yer yerinden|[!?]{2,}")
    private val impact = turkishRegex("kredi kartı.*(yapılandır|düzenleme)|vergi sistemi|yaptırım paketi|faiz karar|politika faiz|merkez bankası|asgari ücret|ateşkes|sıkıyönetim|seçim sonuç|olağanüstü hal|tahliye kararı|tsunami|meclis.*kabul edildi|salgın ilan")

    internal val largeQuake = turkishRegex(
        """(?<![\d.:,])[5-9][,.]\d\s*(?:büyüklüğünde|şiddetinde|büyüklüğündeki)\s+(?:bir\s+)?deprem|""" +
            """deprem(?:in)?\s*[:–-]?\s*(?:büyüklüğü\s*)?[5-9][,.]\d(?![\d.:])""")
    private val urgent = turkishRegex("acil tahliye|tsunami|darbe girişimi|hava sahası kapatıldı|savaş ilan|afet bölgesi|seferberlik|terör saldırısı|patlama meydana geldi|ceasefire|evacuation order|state of emergency")
    // Distinguish a decision with public consequences from a headline that just mentions the topic.
    private val decision = turkishRegex(
        """(?:hava sahası|gemi trafiği|deniz trafiği|sınır kapı).{0,40}(?:kapat|kapan|durdur|yeniden aç)|""" +
            """(?:zorunluluğu|zorunluluk|düzenleme|yasası|kanunu|yönetmeliği|yasağı) (?:geldi|ertelendi|kaldırıldı|kabul edildi|yürürlüğe girdi)|""" +
            """(?:müzakere|görüşme|anlaşma|ticaret anlaşması).{0,24}(?:askıya alındı|iptal edildi|yürürlüğe girdi)|""" +
            """(?:eğitime|öğretime).{0,20}ara verildi|okullar tatil edildi|""" +
            """(?:faizi|faiz oranı).{0,32}(?:sabit tut|indirdi|artırdı|düşürdü)|""" +
            """(?:asgari ücret|emekli maaş).{0,40}(?:lira oldu|liraya yüksel|zam yapıldı|belli oldu|açıklandı)|""" +
            """ateşkes (?:ilan edildi|sağlandı|başladı|yürürlüğe girdi)|tahliye emri|salgın ilan|geniş çaplı saldırı|""" +
            """airspace closed|interest rates? (?:cut|raised|held)|ceasefire agreed|evacuation order""")
    internal fun publicOutcome(title: String) = !title.endsWith("?") &&
        (urgent.containsMatchIn(title) || decision.containsMatchIn(title) || largeQuake.containsMatchIn(title) ||
            AlertPriority.disaster(title) || founded.containsMatchIn(title))
    // A body of the state or of politics set up ("hükümet kuruldu", "... Koordinasyonu kuruldu").
    private val founded = turkishRegex("""(?:hükümet|koalisyon|konsey|komisyon|koordinasyon|kurul|parti|ittifak|bakanlık)\p{L}{0,5} kuruldu""")
    fun highImpact(title: String) = impact.containsMatchIn(title) || publicOutcome(title)

    private val indirect = turkishRegex(
        """(?:detayları(?:nı)?|ayrıntıları(?:nı)?|perde arkasını|toplantıyı|görüşmeyi) (?:paylaştı|anlattı|açıkladı)[.!…]*$|""" +
            """(?:gördü|beğendi).{0,60}dan istedi[.!…]*$|(?:tarihi belli oldu|ortak çağrı|geri sayım başladı)[.!…]*$""")

    // Service and teaser pieces: "...: İşte 2027 tutarları", "269 kalemi tek tek açıkladı", "kimsenin bilmediği detay".
    private val teaser = turkishRegex("""(?:^|[:!.,;–-]\s*)işte\b|tek tek (?:açıkladı|anlattı|sıraladı|hesapladı)|kimsenin bilmediği|bilinmeyen (?:detay|ayrıntı)""")

    fun vague(title: String) = title.length > 110 || bait.containsMatchIn(title) || indirect.containsMatchIn(title) ||
        teaser.containsMatchIn(title) || title.endsWith("?")

    private val englishWords = setOf("the", "has", "have", "been", "is", "are", "was", "were", "of", "and", "to", "in", "for",
        "with", "after", "over", "says", "said", "will", "from", "on", "at", "by", "an", "a", "its", "his", "her", "their")
    private val turkishWords = setOf("ve", "ile", "bir", "için", "de", "da", "bu", "şu", "çok", "daha", "en", "gibi", "olarak", "sonra", "önce", "yeni")

    /** A line in another language than the edition's, like an outlet's English story in the Türkiye feed. */
    fun foreign(line: String, language: String): Boolean {
        if (language != "tr") return false
        val words = Breaking.norm(line).split(Regex("""[^\p{L}]+""")).filter { it.isNotEmpty() }
        return words.count { it in englishWords } >= 2 && words.none { it in turkishWords }
    }

    // Google and the publisher feed can use a brand, an agency abbreviation or a domain.
    internal fun sourceKey(a: Article): String {
        val key = outletQuery(a.source).removeSuffix("comtr").removeSuffix("com")
        return when (key) {
            "anadoluajansi", "aa" -> "aa"
            "demirorenhaberajansi", "dha" -> "dha"
            "ihlashaberajansi", "iha" -> "iha"
            else -> key
        }
    }

    internal fun sourceCount(stories: List<Article>) =
        stories.mapTo(HashSet(), ::sourceKey).count { it.isNotEmpty() }

    fun light(t: List<Article>) = rank(t.take(15), emptyList()).filter { Classify.of(it) == null }.take(15)

    fun rank(t: List<Article>, o: List<Article>, now: Long = System.currentTimeMillis(), language: String = "tr"): List<Article> {
        val order = t.mapIndexed { i, a -> a.link to i }.toMap()
        val pool = (t + o).distinctBy { it.link }.filter {
            it.link.isNotBlank() && !filler(it.title) &&
                (it.time == 0L || it.time in (now - 36 * 3600000L)..(now + 900000L))
        }
        return Breaking.cluster(pool, keepAll = true).mapNotNull { group ->
            val sources = sourceCount(group)
            val pos = group.minOf { order[it.link] ?: Int.MAX_VALUE }
            if (pos >= 12 && sources < 2) return@mapNotNull null
            val headline = group.minBy { (if (foreign(it.title, language)) 20 else 0) + (if (vague(it.title)) 10 else 0) +
                (if (publicOutcome(it.title)) -4 else 0) +
                (if (it.summary.isBlank()) 1 else 0) + (if (it.time == 0L) 1 else 0) + (if (Breaking.cleanTitle(it.title) != it.title) 2 else 0) }
            val publicInterest = highImpact(headline.title)
            val nicheStory = Classify.of(headline) != null
            if (nicheStory && sources < 4) return@mapNotNull null
            if (pos == Int.MAX_VALUE && sources < (if (publicInterest) 2 else 3)) return@mapNotNull null
            if (sources < 2 && vague(headline.title)) return@mapNotNull null
            val newest = group.maxOf { it.time }
            val age = if (newest == 0L) 15f else (now - newest).coerceAtLeast(0L) / 3600000f
            // Reprints still appear as alternatives, with a smaller contribution to rank.
            val variants = group.distinctBy { Breaking.norm(Breaking.cleanTitle(it.title)) }.size
            val distinct = minOf(variants, sources, 5)
            val coverage = distinct * 1.2f + (sources.coerceAtMost(5) - distinct) * 0.35f
            val prominence = (12 - pos).coerceAtLeast(0) * 0.18f
            val niche = if (nicheStory) 3f else 0f
            val score = coverage + prominence - age * 0.14f - niche +
                (if (publicOutcome(headline.title)) 2.7f else if (publicInterest) 1.7f else 0f) - (if (vague(headline.title)) 3f else 0f)
            score to (listOf(headline) + group.sortedByDescending { it.time }).distinctBy(::sourceKey)
        }.sortedByDescending { it.first }.take(30).flatMap { it.second }
    }
}
