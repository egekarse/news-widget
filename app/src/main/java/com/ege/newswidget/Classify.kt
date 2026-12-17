package com.ege.newswidget

/**
 * Guesses a story's category from its outlet, its address and its headline, so categories that
 * are turned off also stay out of Top stories, Latest, the widget, alerts and the briefing.
 */
object Classify {
    private val SPORTS_SITES = listOf(
        "fanatik", "fotomac", "ntvspor", "sporx", "ajansspor", "aspor", "beinsports", "trtspor", "fenerbahce.org",
        "galatasaray.org", "bjk.com", "trabzonspor", "goal.com", "espn", "skysports", "marca", "as.com", "mundodeportivo",
        "sport.es", "gazzetta", "corrieredellosport", "tuttosport", "kicker", "sport1", "lequipe", "rmcsport", "eurosport",
        "transfermarkt", "fotospor", "sabahspor", "haberturk.com/spor", "hurriyet.com.tr/sporarena", "milliyet.com.tr/skorer",
        "sozcu.com.tr/spor", "ntv.com.tr/spor", "bbc.com/sport", "bbc.co.uk/sport", "theathletic", "uefa.com", "fifa.com",
    )
    private val SPORTS_PATH = Regex("/(spor|sport|sports|futbol|football|deportes|calcio|fussball|basketbol|basketball|skorer|sporarena)(/|-|$)", RegexOption.IGNORE_CASE)
    private val SPORTS_WORDS = listOf(
        "süper lig", "superlig", "maçı", "maçta", "maçın", "golü", "gol attı", "teknik direktör", "transfer", "derbi",
        "milli takım", "şampiyonlar ligi",
        "avrupa ligi", "konferans ligi", "uefa", "fifa", "tff", "basketbol", "euroleague", "voleybol", "formula 1", "nba",
        "premier league", "la liga", "laliga", "serie a", "bundesliga", "champions league", "europa league", "world cup",
        "real madrid", "barcelona fc", "fc barcelona", "atlético", "manchester united", "manchester city",
        "chelsea", "juventus", "inter milan", "bayern", "psg", "tennis", "grand slam", "wimbledon",
        "fichaje", "entrenador", "golazo", "mundial de clubes",
    )
    /**
     * Clubs and sports roles, matched with any Turkish ending ("Fenerbahçeli", "Galatasaray'ın", "futbolcunun"),
     * so a story about a player's tax debt or a club's finances counts as sports too.
     */
    private val SPORTS_STEMS = Regex(
        "(^|\\W)(fenerbahçe|galatasaray|beşiktaşlı|beşiktaş(?![\\p{L}])|trabzonspor|başakşehir|samsunspor|" +
            "futbolcu|basketbolcu|voleybolcu|kaleci|antrenör)",
    )
    // Not the club: the district, the school, the university.
    private val NOT_CLUB = Regex("belediye|üniversite|lisesi|ilçe|kaymakam", RegexOption.IGNORE_CASE)

    private val SHOWBIZ_SITES = listOf("magazin", "medyafaresi", "showtv", "starbilgi", "ntvmsnbc.com/magazin")
    private val SHOWBIZ_PATH = Regex("/(magazin|kelebek|televizyon|dizi|showbiz|entertainment|celebrity|gente|famosos)(/|-|$)", RegexOption.IGNORE_CASE)
    private val SHOWBIZ_WORDS = listOf("dizisi", "yeni bölüm", "fragman", "reyting", "ünlü oyuncu", "magazin", "netflix dizi", "sevdan bir ateş")

    /** "SPORTS", "ENTERTAINMENT", or null when it can't tell. */
    fun of(a: Article): String? {
        val where = (a.site + " " + a.link + " " + a.source).lowercase()
        val title = " " + Breaking.norm(a.title) + " "
        return when {
            SPORTS_SITES.any { it in where } || SPORTS_PATH.containsMatchIn(a.link) -> "SPORTS"
            SHOWBIZ_SITES.any { it in where } || SHOWBIZ_PATH.containsMatchIn(a.link) -> "ENTERTAINMENT"
            hits(title, SPORTS_WORDS) >= 1 && !title.contains("ekonomi") -> "SPORTS"
            SPORTS_STEMS.containsMatchIn(title) && !NOT_CLUB.containsMatchIn(title) -> "SPORTS"
            hits(title, SHOWBIZ_WORDS) >= 1 -> "ENTERTAINMENT"
            else -> null
        }
    }

    // One compiled pattern per word list, built once, instead of a new regex per word per story.
    private val wordRx = HashMap<List<String>, Regex>()
    private fun hits(text: String, words: List<String>): Int {
        val rx = synchronized(wordRx) {
            wordRx.getOrPut(words) { Regex("(^|\\W)(" + words.joinToString("|") { Regex.escape(it) } + ")(\\W|$)") }
        }
        return if (rx.containsMatchIn(text)) 1 else 0
    }

    /** Whether a story's category is one the user turned off. Only the two that are easy to tell apart count. */
    fun hidden(a: Article, topics: List<String>): Boolean {
        val c = of(a) ?: return false
        if (c in topics) return false
        // A story about one of the user's own keywords stays.
        val t = Breaking.norm(a.title)
        if (topics.any { it.startsWith("k:") && t.contains(Breaking.norm(it.removePrefix("k:"))) }) return false
        // Football or a keyword that is the story's own subject keeps it.
        if (c == "SPORTS" && "s:football" in topics) return false
        return true
    }
}
