package com.ege.newswidget

/** The player must look up exactly the list displayed by the pager. */
internal fun feedKey(topic: String, region: Region, tabs: List<Region>, translate: Boolean): String {
    val personal = topic == ForYou.ID
    val base = if (personal) "$topic|${tabs.joinToString { it.name }}" else "${region.name}|$topic"
    return if (translate && (personal || region.lang != "tr" || topic in setOf("s:space", "s:gaming", "s:ai"))) "$base|tr" else base
}

internal fun worldKey(s: AppSettings) = if (!s.international) "TURKIYE|WORLD|local"
    else "WORLD|mixed|" + s.customOutlets.hashCode() + if (s.translate) "|tr" else ""

internal fun personalKey(s: AppSettings): String {
    val choices = listOf(s.personalize, s.topics, s.alertWords, s.muted, s.mutedWords, s.customOutlets, s.international)
    return feedKey(ForYou.ID, s.home, s.tabs(), s.translate) + "|" + choices.hashCode()
}
