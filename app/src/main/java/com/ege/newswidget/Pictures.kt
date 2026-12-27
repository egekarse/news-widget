package com.ege.newswidget

import android.content.Context
import coil.EventListener
import coil.ImageLoader
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult

/** Gözet's one picture loader for the feed, the reader and the widget settings. */
internal object Pictures {
    fun loader(context: Context): ImageLoader = ImageLoader.Builder(context)
        .apply { if (BuildConfig.DEBUG) eventListener(Timing) }
        .build()

    /** Debug builds log where each picture came from and how long it took, for the emulator's measurements. */
    private object Timing : EventListener {
        private val started = java.util.concurrent.ConcurrentHashMap<ImageRequest, Long>()
        override fun onStart(request: ImageRequest) { started[request] = android.os.SystemClock.elapsedRealtime() }
        override fun onSuccess(request: ImageRequest, result: SuccessResult) {
            val ms = started.remove(request)?.let { android.os.SystemClock.elapsedRealtime() - it } ?: -1
            android.util.Log.i("PulsePic", "ok src=${result.dataSource} ms=$ms")
        }
        override fun onError(request: ImageRequest, result: ErrorResult) {
            started.remove(request); android.util.Log.i("PulsePic", "fail")
        }
        override fun onCancel(request: ImageRequest) { started.remove(request) }
    }
}
