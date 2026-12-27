package com.ege.newswidget

/**
 * Keeps a category on its subject where an outlet writes about more than that subject (Ege, Dec 27: Oyun showed design,
 * film and "Google Play nedir" stories). Two kinds of rule, from the feed check of Dec 27 (davranis.md, 16):
 * - [mixed]: the outlet's story must name the subject (a broad outlet in a narrow category).
 * - [side]: the story is left out only when it is clearly about the outlet's other subject (a game site's film news)
 *   and doesn't name the category's own, so game stories without a keyword stay.
 * The category's own Google search is held to the subject words in [searched] categories, where one loose word
 * brought in unrelated sites. Outlets that belong wholly to a subject have no rule.
 */
internal object TopicFilter {
    private fun rx(s: String) = turkishRegex(s)

    val words: Map<String, Regex> = mapOf(
        "s:gaming" to rx("oyun(?!cu)|game|gaming|gamer|playstation|ps5|ps4|xbox|nintendo|switch 2|steam|konsol|console|espor|e-spor|esports|" +
            "turnuva|valorant|league of legends|\\blol\\b|cs2|counter-strike|fortnite|minecraft|roblox|gta|pokémon|pokemon|zelda|mario|dlc|" +
            "yama|patch|early access|erken erişim|rpg|mmo|fps|ubisoft|activision|blizzard|riot|epic games|bethesda|capcom|sega|square enix|" +
            "bandai|fromsoftware|indie|remaster|remake|speedrun|twitch|tarkov|metroid|final fantasy|resident evil|elden ring|call of duty|" +
            "battlefield|assassin|witcher|cyberpunk|baldur|diablo|overwatch|starfield|halo|sims|fifa|ea sports|pc oyun|mobil oyun"),
        "s:startups" to rx("girişim|startup|start-up|yatırım turu|yatırım aldı|yatırım alan|fon |fonu|melek yatırım|tohum|seed|seri [abc]|series [abc]|" +
            "unicorn|decacorn|kurucu|founder|funding|raise|raised|venture|vc |değerleme|valuation|hızlandırıcı|accelerator|kuluçka|incubator|" +
            "satın al|acquire|acquisition|exit|halka arz|ipo|teknopark|ekosistem|ecosystem|milyon dolar|million|scale-up|y combinator"),
        "s:marketing" to rx("pazarlama|reklam|marka|kampanya|ajans|tüketici|müşteri|sosyal medya|influencer|içerik|iletişim|halkla ilişkiler|" +
            "medya planlama|satış|perakende|e-ticaret|sponsor|lansman|slogan|ödül|effie|kristal elma|cannes lions|marketing|advertis|" +
            "\\bads?\\b|brand|campaign|agency|consumer|commercial|cmo|retail|social media|creator|seo|sem\\b"),
        "s:logistics" to rx("lojistik|kargo|taşıma|taşımacılık|nakliye|liman|tedarik|depo|antrepo|konteyner|navlun|gemi|denizcilik|tır|kamyon|" +
            "demiryolu|yük|filo|ihracat|ithalat|gümrük|e-ticaret|kurye|dağıtım|havayolu kargo|logistics|freight|shipping|supply chain|port|" +
            "warehouse|container|cargo|truck|rail|delivery|fleet"),
        "s:energy" to rx("enerji|elektrik|doğalgaz|doğal gaz|petrol|akaryakıt|güneş|rüzgar|nükleer|yenilenebilir|santral|hidrojen|batarya|" +
            "şebeke|kömür|energy|power|electric grid|grid|oil|gas|solar|wind|nuclear|renewable|battery|batteries|storage|hydrogen|coal|lng|" +
            "opec|utility|utilities|heat pump|geothermal|offshore wind|charging network"),
        "s:cars" to rx("otomobil|araba|araç|motor|elektrikli otomobil|suv|sedan|car\\b|cars\\b|vehicle|\\bev\\b|\\bevs\\b|suv|truck|pickup|" +
            "sedan|hatchback|crossover|tesla|rivian|lucid|hyundai|kia|toyota|ford|gm\\b|chevrolet|bmw|mercedes|audi|volkswagen|vw\\b|porsche|" +
            "byd|nissan|honda|polestar|volvo|range|mile|charging|drive|driving"),
        "s:culture" to rx("sanat|kültür|sergi|müze|kitap|roman|yazar|şiir|tiyatro|sinema|film|festival|konser|müzik|opera|bale|edebiyat|" +
            "art\\b|arts|artist|culture|exhibition|museum|book|novel|author|poet|poetry|theater|theatre|film|movie|music|album|song|singer|" +
            "dance|opera|orchestra|jazz|gospel|bluegrass|painting|sculpture|gallery|literature|comedy|play\\b|broadway|craft"),
        "s:crypto" to rx("kripto|bitcoin|btc|ethereum|eth\\b|coin|token|blockchain|defi|nft|stablecoin|binance|solana|xrp|wallet|cüzdan|" +
            "crypto|dao\\b|staking|exchange|exploit|bridge|on-chain|onchain|layer 2|l2\\b|airdrop|etf"),
    )

    /** Outlets whose stories must name the category's subject. */
    val mixed: Map<String, Set<String>> = mapOf(
        "s:startups" to setOf("Swipeline", "FounderN"),
        "s:logistics" to setOf("Taşıma Dünyası"),
        "s:marketing" to setOf("Marketing Türkiye", "Campaign Türkiye"),
        "s:energy" to setOf("CleanTechnica", "Electrek"),
        "s:cars" to setOf("Electrek"),
        "s:culture" to setOf("NPR Arts"),
        "s:crypto" to setOf("The Defiant"),
    )

    /** Outlets of another subject too, with words for that other subject. */
    private val other: Map<String, Regex> = mapOf(
        "s:gaming" to rx("film|movie|dizi|series|show\\b|tv\\b|season|sezon|episode|bölüm|hbo|netflix|disney\\+|apple tv|prime video|" +
            "paramount|marvel|avengers|dc |batman|superman|harry potter|star wars|box office|gişe|oyuncu kadrosu|cast\\b|director|yönetmen|" +
            "anime|manga|comic|çizgi roman|bilimkurgu filmleri|deal|deals|save \\d+%|% off|gift card|ecard|e-gift|subscription|abonelik|" +
            "kindle|laptop|ekran kartı|graphics card|gpu|monitor"),
        "s:marketing" to rx("cable news ratings|tvnewser|#asknewser|ratings:"),
    )
    val side: Map<String, Set<String>> = mapOf(
        "s:gaming" to setOf("FRPNET", "IGN", "Polygon", "Kotaku"),
        "s:marketing" to setOf("Adweek"),
    )

    /** Categories whose Google search must name the subject. */
    val searched = setOf("s:gaming", "s:startups")

    private fun text(a: Article) = a.title + " " + a.summary.take(300)

    /** Whether [a] from [source] stays in [topic]; [search] marks the category's own Google search. */
    fun fits(topic: String, a: Article, source: String = a.source, search: Boolean = false): Boolean {
        val w = words[topic]
        if (search) return topic !in searched || w == null || w.containsMatchIn(a.title)
        if (source in mixed[topic].orEmpty()) return w == null || w.containsMatchIn(text(a))
        if (source in side[topic].orEmpty()) {
            val t = a.title
            return !(other.getValue(topic).containsMatchIn(t) && (w == null || !w.containsMatchIn(t)))
        }
        return true
    }
}
