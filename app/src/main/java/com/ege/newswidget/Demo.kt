package com.ege.newswidget

/**
 * Invented sample content for store screenshots. Only debug builds on a test emulator turn it on
 * (see Distribution.demo); Play builds always have none.
 */
internal interface DemoContent {
    fun feed(): List<Article>
    fun text(link: String): ReadResult.Text?
    fun summary(link: String): String?
}

internal object Demo {
    @Volatile var content: DemoContent? = null
}
