package com.ege.newswidget

import android.content.Context
import android.content.Intent
import android.net.Uri

internal fun Uri.isNewsPage(): Boolean =
    (scheme.equals("https", true) || scheme.equals("http", true)) &&
        !host.isNullOrBlank() && userInfo == null

/** Opens a story in the app's own viewer, from the widget or a notification. */
object OpenArticle {
    private const val ACTION = "com.ege.newswidget.OPEN_ARTICLE"


    /** [reader]: open in Pulse's reader even when stories normally open on the outlet's site. */
    fun intent(context: Context, a: Article, reader: Boolean = false): Intent = Intent(context, MainActivity::class.java)
        .setAction(ACTION)
        .setData(Uri.parse(a.link))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra("title", a.title)
        .putExtra("source", a.source)
        .putExtra("time", a.time)
        .putExtra("summary", a.summary.take(1200))
        .putExtra("image", a.image)
        .putExtra("site", a.site)
        .putExtra("reader", reader)

    fun wantsReader(intent: Intent?) = intent?.action == Intent.ACTION_VIEW || intent?.getBooleanExtra("reader", false) == true

    /** The story an intent asks to open, if any. */
    fun read(intent: Intent?): Article? {
        if (intent?.action == Intent.ACTION_VIEW) return ArticleLinks.parse(intent.dataString.orEmpty())
        if (intent?.action != ACTION) return null
        val link = intent.data?.takeIf { it.isNewsPage() }?.toString() ?: return null
        return Article(
            title = intent.getStringExtra("title").orEmpty(), link = link,
            source = intent.getStringExtra("source").orEmpty(), time = intent.getLongExtra("time", 0L),
            summary = intent.getStringExtra("summary").orEmpty(), image = intent.getStringExtra("image").orEmpty(),
            site = intent.getStringExtra("site").orEmpty(),
        )
    }
}
