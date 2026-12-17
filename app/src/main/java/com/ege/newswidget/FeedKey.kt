package com.ege.newswidget

/** The player must look up exactly the list displayed by the pager. */
internal fun feedKey(topic: String, region: Region, tabs: List<Region>, translate: Boolean): String {
    val personal = topic == ForYou.ID
    val base = if (personal) "$topic|${tabs.joinToString { it.name }}" else "${region.name}|$topic"
    return if (translate && (personal || region.lang != "tr")) "$base|tr" else base
}
