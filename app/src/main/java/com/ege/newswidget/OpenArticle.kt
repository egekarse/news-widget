package com.ege.newswidget

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow

/** Opens a story in the app's own viewer, from the widget or a notification. */
object OpenArticle {
    private const val ACTION = "com.ege.newswidget.OPEN_ARTICLE"

    /** A story waiting to be shown when the app comes up. */
    val pending = MutableStateFlow<Article?>(null)

    fun intent(context: Context, a: Article): Intent = Intent(context, MainActivity::class.java)
        .setAction(ACTION)
        .setData(Uri.parse(a.link))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra("title", a.title)
        .putExtra("source", a.source)
        .putExtra("time", a.time)
        .putExtra("summary", a.summary.take(1200))
        .putExtra("image", a.image)
        .putExtra("site", a.site)

    fun read(intent: Intent?) {
        if (intent?.action != ACTION) return
        val link = intent.dataString ?: return
        pending.value = Article(
            title = intent.getStringExtra("title").orEmpty(), link = link,
            source = intent.getStringExtra("source").orEmpty(), time = intent.getLongExtra("time", 0L),
            summary = intent.getStringExtra("summary").orEmpty(), image = intent.getStringExtra("image").orEmpty(),
            site = intent.getStringExtra("site").orEmpty(),
        )
    }
}
