package com.ege.newswidget

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import java.io.IOException

/** Only explicit votes on this device. No publisher-wide penalty for one story. */
internal class NotificationPreferences(notices: List<Notice>) {
    private val votes = notices.flatMap { item ->
        item.stories.mapNotNull { (article, line) ->
            val vote = item.votes[article.link] ?: return@mapNotNull null
            contentTerms(line) to vote
        }
    }

    fun score(title: String): Int {
        if (votes.isEmpty()) return 0
        val words = contentTerms(title)
        val score = votes.sumOf { (voted, vote) ->
            if (words.count { it in voted } >= 2) vote else 0
        }.coerceIn(-2, 2)
        // A vote can never lower an emergency's priority.
        return if (score < 0 && AlertPriority.isCritical(title)) 0 else score
    }

    fun allows(story: List<Article>, settings: AppSettings): Boolean {
        if (votes.isEmpty() || !settings.personalize || story.any { AlertPriority.isCritical(it.title) ||
                settings.alertWords.any { word -> Breaking.follows(it.title, word) } }) return true
        return score(story.first().title) >= 0 || Gundem.sourceCount(story) > settings.sensitivity.outlets
    }

    companion object {
        val NONE = NotificationPreferences(emptyList())
    }
}

internal fun voteIcon(value: Int, selected: Boolean): Int = when {
    value > 0 -> if (selected) R.drawable.ic_more_like_filled else R.drawable.ic_more_like
    else -> if (selected) R.drawable.ic_less_filled else R.drawable.ic_less
}

internal fun Notification.Builder.addFeedbackActions(context: Context, sentAt: Long, id: Int) {
    for (vote in listOf(1, -1)) {
        val intent = Intent(context, NotificationVoteReceiver::class.java)
            .setData(Uri.parse("kesit://vote/$sentAt/$id/$vote"))
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val title = context.getString(if (vote == 1) R.string.notification_more else R.string.notification_less)
        val icon = android.graphics.drawable.Icon.createWithResource(context, voteIcon(vote, false))
        val action = Notification.Action.Builder(icon, title, pending)
        if (Build.VERSION.SDK_INT >= 28) action.setSemanticAction(
            if (vote == 1) Notification.Action.SEMANTIC_ACTION_THUMBS_UP else Notification.Action.SEMANTIC_ACTION_THUMBS_DOWN
        )
        if (Build.VERSION.SDK_INT >= 31) action.setAuthenticationRequired(true)
        addAction(action.build())
    }
}

/** A system action sets a vote once, even after process death or a repeated tap. */
class NotificationVoteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val parts = intent.data?.pathSegments?.takeIf { it.size == 3 } ?: return
        val sentAt = parts[0].toLongOrNull() ?: return
        val id = parts[1].toIntOrNull() ?: return
        val vote = parts[2].toIntOrNull()?.takeIf { it == 1 || it == -1 } ?: return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Main).launch {
            try {
                if (app.appStore.data.first().appSettings().personalize &&
                    app.voteOnNotice(sentAt, vote, notificationId = id)) {
                    Toast.makeText(app, R.string.thanks, Toast.LENGTH_SHORT).show()
                }
            } catch (_: IOException) {
                // If preferences are unavailable, do not infer consent.
            } finally {
                pending.finish()
            }
        }
    }
}
