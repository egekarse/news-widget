package com.ege.newswidget

import java.net.URI

/** Google may return a mention from another publisher. Never relabel that result. */
internal fun Publisher.siteScope(): String? {
    if (!url.startsWith("https://news.google.com/rss/search?")) return null
    val query = runCatching { URI(url).query }.getOrNull() ?: return null
    return query.substringAfter("q=site:", "").substringBefore('+').substringBefore(' ')
        .substringBefore('&').substringBefore('/').lowercase().removePrefix("www.").ifBlank { null }
}

internal fun Article.fromSite(scope: String): Boolean {
    val domain = outletHost()
    return domain == scope || domain.endsWith(".$scope")
}

// A personalised feed keeps just twelve candidates per topic. Rotate the smaller
// publisher pool, keeping space for favourites and for discovery. Full tabs use all feeds.
internal class TopicSample(
    muted: List<String>,
    favourites: List<String>,
    private val now: Long,
) {
    private val hidden = muted.toSet()
    private val preferred = favourites.toSet()

    fun select(all: List<Publisher>): List<Publisher> {
        val available = all.filterNot { it.name in hidden }
        if (available.size <= 4) return available
        val offset = ((now / 1_800_000L) % available.size).toInt()
        val rotated = available.drop(offset) + available.take(offset)
        val pinned = rotated.filter { it.name in preferred }.take(2)
        return pinned + rotated.filterNot { it in pinned }.take(4 - pinned.size)
    }
}

private val politics = Regex(
    """\b(?:TBMM|hükümet|meclis|cumhurbaşkan|bakan|siyas|seçim|milletvekil|parti|muhalefet|CHP|MHP|DEM Parti|AK Parti|AKP|İYİ Parti|Erdoğan|Bahçeli|Özgür Özel|İmamoğlu|kurultay|anayasa)""",
    RegexOption.IGNORE_CASE,
)
// Some business outlets also syndicate their entire general-news wire.
private val mixedBusiness = setOf("Dünya", "Ekonomim", "Patronlar Dünyası", "Borsa Gündem", "Finans Gündem", "Borsa ve Gündem")
private val economy = Regex(
    """ekonom|ticaret|yatırım|üretim|ihracat|ithalat|hisse|borsa|faiz|istihdam|işsiz|maaş|ücret|şirket|satış|gelir|""" +
        """dolar|euro\b|lira|petrol|döviz|altın\b|gümüş|endeks|banka|kredi|enflasyon|vergi|piyasa|maliye|finans|""" +
        """\b(?:zam|bist|spk|fed|imf|bddk|tcmb|kobi|ceo|sgk|bütçe|kirala|sigorta|halka arz)|sermaye|sanayi|sektör|fiyat|holding|temettü""",
    RegexOption.IGNORE_CASE,
)
private val excluded = setOf("PC Gamer", "GamesRadar+", "TechCrunch", "Space.com", "NASA")
private val turkish = Regex("""(?-i:[çğıöşüÇĞİÖŞÜ])|\b(?:ve|ile|bir|için|yeni|olan|oldu|etti|ilk|son|daha|kadar|bu|oyun|geldi|yok|var)\b""", RegexOption.IGNORE_CASE)
private val english = Regex("""\b(?:the|and|are|from|with|for|this|that|after|into|has|its|how|why|will|what|you|your|of|to|in|on|is|at)\b""", RegexOption.IGNORE_CASE)

internal fun localHeadline(topic: String, a: Article): Boolean {
    if (a.source in excluded) return false
    if (!turkish.containsMatchIn(a.title) &&
        (a.source == "Defence Turkey" || english.findAll(a.title).take(2).count() == 2)) return false
    return when (topic) {
        "s:politics" -> politics.containsMatchIn(a.title)
        "s:economy", "BUSINESS" -> a.source !in mixedBusiness || economy.containsMatchIn(a.title)
        else -> true
    }
}

// Two otherwise valid publisher feeds ship malformed channel metadata.
internal fun normalizeFeedXml(xml: String): String {
    val header = xml.take(1024)
    val media = "xmlns:media=\"http://search.yahoo.com/mrss/\""
    return when {
        "$media $media" in header -> xml.replaceFirst("$media $media", media)
        "Fast Company T&uuml;rkiye" in header -> xml.replace("&uuml;", "ü").replace("&nbsp;", " ")
        else -> xml
    }
}
