package com.ege.newswidget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps this phone in the topics that match its settings, and out of Firebase Cloud Messaging when alerts are off. */
internal object ServerPush {
    private const val WEEK = 7 * 86_400_000L
    private val lock = Mutex()
    private fun prefs(context: Context) = context.getSharedPreferences("server_push", Context.MODE_PRIVATE)

    suspend fun sync(context: Context, s: AppSettings) = lock.withLock {
        // Firebase starts only after the notice and terms are accepted.
        if (!Decisions.current(context)) return@withLock
        val wanted = pushTopics(s, channelAllowed(context, "breaking"), channelAllowed(context, Highlights.CHANNEL))
        val prefs = prefs(context)
        val joined = prefs.getStringSet("topics", emptySet()).orEmpty().toSet()
        val recent = System.currentTimeMillis() - prefs.getLong("at", 0L) in 0 until WEEK
        if (wanted == joined && (recent || wanted.isEmpty())) return@withLock
        try {
            val fcm = FirebaseMessaging.getInstance()
            if (wanted.isEmpty()) {
                // Leaving altogether: the token goes, its topics with it, and so does the installation id.
                fcm.deleteToken().await()
                FirebaseInstallations.getInstance().delete().await()
                prefs.edit().clear().apply()
                return@withLock
            }
            // Join first, so a change of frequency never leaves a gap. The same story still shows only once.
            for (topic in if (recent) wanted - joined else wanted) {
                fcm.subscribeToTopic(topic).await()
                prefs.edit().putStringSet("topics", joined + wanted).apply()
            }
            for (topic in joined - wanted) fcm.unsubscribeFromTopic(topic).await()
            prefs.edit().putStringSet("topics", wanted).putLong("at", System.currentTimeMillis()).apply()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Tried again with the next background check; until then that check finds the news by itself.
            android.util.Log.w("ServerPush", "Topics not updated: " + e.javaClass.simpleName)
        }
    }

    fun forget(context: Context) = prefs(context).edit().putLong("at", 0L).apply()
}

class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val story = PushStory.parse(message.data) ?: return
        val app = applicationContext
        // Android gives this method 20 seconds. If the phone's own check holds the history longer than that, a job takes over.
        val done = runBlocking {
            withTimeoutOrNull(12_000) {
                try { receivePush(app, story) } catch (e: java.io.IOException) { android.util.Log.w("ServerPush", "Not shown", e) }
                true
            }
        }
        if (done == null) WorkManager.getInstance(app).enqueue(
            OneTimeWorkRequestBuilder<PushWorker>().setInputData(workDataOf(*message.data.toList().toTypedArray())).build()
        )
    }

    // A new token starts without topics; the next sync joins them again.
    override fun onNewToken(token: String) = ServerPush.forget(applicationContext)
}

class PushWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        PushStory.parse(inputData.keyValueMap.mapValues { it.value.toString() })?.let { receivePush(applicationContext, it) }
        return Result.success()
    }
}
