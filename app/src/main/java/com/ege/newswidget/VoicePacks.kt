package com.ege.newswidget

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.InputStream
import java.io.OutputStream

/** The natural voices' model files: whether they're on the phone, and their downloads. */
object VoicePacks {
    /** Exact download sizes, from the models branch. */
    fun bytes(voice: VoiceEngine): Long = when (voice) {
        VoiceEngine.YAZGI -> 150_076_531L
        VoiceEngine.EMA -> 34_974_740L
        VoiceEngine.PHONE -> 0L
    }

    fun megabytes(voice: VoiceEngine): Int = ((bytes(voice) + 500_000) / 1_000_000).toInt()

    fun ready(ctx: Context, voice: VoiceEngine): Boolean = when (voice) {
        VoiceEngine.YAZGI -> YazgiVoice.ready(ctx)
        VoiceEngine.EMA -> EmaVoice.ready(ctx)
        VoiceEngine.PHONE -> true
    }

    sealed interface Status {
        data object Ready : Status
        data object Missing : Status
        /** Queued until the phone is on Wi-Fi. */
        data object WaitingForWifi : Status
        data class Downloading(val percent: Int) : Status
        data object Failed : Status
    }

    private fun work(voice: VoiceEngine) = "voice-pack-${voice.name.lowercase()}"

    /**
     * Downloads one voice. On mobile data only when the person said yes to it; otherwise it waits for Wi-Fi.
     * [chosen] is false for the automatic download of a voice that was already selected before a reinstall.
     */
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("voice", Context.MODE_PRIVATE)

    /** The person asked for this voice's download at some point, so it may come back by itself on Wi-Fi. */
    fun wanted(ctx: Context, voice: VoiceEngine) = prefs(ctx).getBoolean("wanted:${voice.name}", false)

    fun download(ctx: Context, voice: VoiceEngine, mobileData: Boolean, chosen: Boolean = true) {
        if (voice == VoiceEngine.PHONE || ready(ctx, voice)) return
        if (chosen) prefs(ctx).edit().putBoolean("wanted:${voice.name}", true).apply()
        val net = if (mobileData) NetworkType.CONNECTED else NetworkType.UNMETERED
        val req = OneTimeWorkRequestBuilder<VoiceDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(net).setRequiresStorageNotLow(true).build())
            .setInputData(workDataOf(VoiceDownloadWorker.VOICE to voice.name, VoiceDownloadWorker.CHOSEN to chosen))
            .build()
        // Saying yes to mobile data replaces a download that was waiting for Wi-Fi.
        WorkManager.getInstance(ctx).enqueueUniqueWork(work(voice),
            if (mobileData) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, req)
    }

    /**
     * A voice the person downloaded before is missing (its files were cleared): fetch it again on Wi-Fi.
     * A voice that is only selected, as on a new install, waits for the person to download it.
     */
    fun resume(ctx: Context, selected: VoiceEngine) {
        if (selected != VoiceEngine.PHONE && wanted(ctx, selected) && !ready(ctx, selected) && Decisions.current(ctx)) {
            download(ctx, selected, mobileData = false, chosen = false)
        }
    }

    fun status(ctx: Context, voice: VoiceEngine): Flow<Status> =
        WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(work(voice)).map { infos ->
            val info = infos.firstOrNull()
            when {
                ready(ctx, voice) -> Status.Ready
                info == null -> Status.Missing
                info.state == WorkInfo.State.RUNNING -> {
                    val done = info.progress.getLong(VoiceDownloadWorker.DONE, 0L)
                    Status.Downloading((done * 100 / bytes(voice)).toInt().coerceIn(0, 99))
                }
                info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED -> Status.WaitingForWifi
                info.state == WorkInfo.State.FAILED -> Status.Failed
                info.state == WorkInfo.State.SUCCEEDED -> if (ready(ctx, voice)) Status.Ready else Status.Failed
                else -> Status.Missing
            }
        }

    /** Copies a download, reporting the bytes copied at most every 256 KB. */
    internal fun copy(input: InputStream, output: OutputStream, progress: (Long) -> Unit) {
        val buffer = ByteArray(1 shl 16)
        var total = 0L
        var reported = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            output.write(buffer, 0, n)
            total += n
            if (total - reported >= 256 * 1024) { progress(total); reported = total }
        }
        progress(total)
    }
}
