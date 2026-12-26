package com.ege.newswidget

/** The player must look up exactly the list displayed by the pager. */
internal fun feedKey(topic: String, region: Region, tabs: List<Region>): String {
    val personal = topic == ForYou.ID
    // Turkish and English together (davranis.md, 1) is its own list: "TURKIYE+WORLD|TOP".
    val editions = if (tabs.size > 1) tabs.joinToString("+") { it.name } else region.name
    return if (personal) "$topic|${tabs.joinToString { it.name }}" else "$editions|$topic"
}

internal fun worldKey(s: AppSettings) = when {
    s.contentLanguage != ContentLanguage.TR -> s.contentLanguage.name + "|WORLD"
    !s.international -> "TURKIYE|WORLD|local"
    else -> "WORLD|mixed|" + s.customOutlets.hashCode()
}

internal fun personalKey(s: AppSettings): String {
    val choices = listOf("catalog-v2", s.personalize, s.topics, s.alertWords, s.muted, s.mutedWords, s.customOutlets, s.international, s.contentLanguage)
    return feedKey(ForYou.ID, s.home, s.tabs()) + "|" + choices.hashCode()
}
