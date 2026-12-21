package com.ege.newswidget

/** The player must look up exactly the list displayed by the pager. */
internal fun feedKey(topic: String, region: Region, tabs: List<Region>): String {
    val personal = topic == ForYou.ID
    return if (personal) "$topic|${tabs.joinToString { it.name }}" else "${region.name}|$topic"
}

internal fun worldKey(s: AppSettings) = if (!s.international) "TURKIYE|WORLD|local"
    else "WORLD|mixed|" + s.customOutlets.hashCode()

internal fun personalKey(s: AppSettings): String {
    val choices = listOf("catalog-v2", s.personalize, s.topics, s.alertWords, s.muted, s.mutedWords, s.customOutlets, s.international)
    return feedKey(ForYou.ID, s.home, s.tabs()) + "|" + choices.hashCode()
}
