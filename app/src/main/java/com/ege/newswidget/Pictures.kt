package com.ege.newswidget

import android.content.Context
import coil.EventListener
import coil.ImageLoader
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult

/** Gözet's one picture loader for the feed, the reader and the widget settings. */
internal object Pictures {
    // Many outlets serve their pictures with no-cache or a few minutes' max-age, so with the cache headers obeyed a
    // picture seen a minute ago went back to the network before it showed (Ege, Dec 27: "Resimler biraz geç
    // yükleniyor sekme değiştirince"). A story's picture doesn't change under the same address, so the disk copy is used.
    fun loader(context: Context): ImageLoader = ImageLoader.Builder(context)
        .respectCacheHeaders(false)
        .memoryCache { coil.memory.MemoryCache.Builder(context).maxSizePercent(0.25).build() }
        .diskCache { coil.disk.DiskCache.Builder().directory(context.cacheDir.resolve("image_cache")).maxSizeBytes(200L * 1024 * 1024).build() }
        .apply { if (BuildConfig.DEBUG) eventListener(Timing) }
        .build()

    /**
     * The first pictures of the lists the person is likely to open next go to the disk ahead of time: only with
     * pictures on, on a network that isn't metered, and a few per list (about 40 KB each), so a category or tab
     * opens with its pictures in place.
     */
    fun prefetch(context: Context, s: AppSettings, lists: List<Pair<Boolean, List<Article>>>, each: Int = 6) {
        if (!s.showImages || s.density == 2) return
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return
        if (cm.isActiveNetworkMetered) return
        val loader = coil.Coil.imageLoader(context)
        for ((fromTop, list) in lists) {
            val urls = list.mapNotNull { a -> a.image.takeIf { it.startsWith("http") } ?: PagePictures.known(a.link) }.distinct().take(each)
            // A list's first picture is its wide featured card; the others are row thumbnails.
            urls.forEachIndexed { i, url ->
                // Already on the phone: the row reads it from there; fetching ahead would only spend time decoding it.
                if (loader.diskCache?.openSnapshot(url)?.use { true } == true) return@forEachIndexed
                loader.enqueue(request(context, url, wide = fromTop && i == 0).newBuilder().setParameter(AHEAD, true, null).build())
            }
        }
    }

    /**
     * One fixed size per kind of picture, so the memory copy is found again whatever the row's text does to its
     * height, and a picture fetched ahead is the same one the row asks for.
     */
    fun request(context: Context, url: String, wide: Boolean): ImageRequest = ImageRequest.Builder(context).data(url)
        .size(if (wide) context.resources.displayMetrics.widthPixels.coerceAtMost(1080) else THUMB_PX)
        .precision(coil.size.Precision.INEXACT).build()
    private const val THUMB_PX = 240
    private const val AHEAD = "ahead"

    /** Debug builds log where each picture came from and how long it took, for the emulator's measurements. */
    private object Timing : EventListener {
        private val started = java.util.concurrent.ConcurrentHashMap<ImageRequest, Long>()
        override fun onStart(request: ImageRequest) { started[request] = android.os.SystemClock.elapsedRealtime() }
        override fun onSuccess(request: ImageRequest, result: SuccessResult) {
            val ms = started.remove(request)?.let { android.os.SystemClock.elapsedRealtime() - it } ?: -1
            val ahead = request.parameters.value<Boolean>(AHEAD) == true
            android.util.Log.i("PulsePic", "ok src=${if (ahead) "AHEAD_" else ""}${result.dataSource} ms=$ms")
        }
        override fun onError(request: ImageRequest, result: ErrorResult) {
            started.remove(request); android.util.Log.i("PulsePic", "fail")
        }
        override fun onCancel(request: ImageRequest) { started.remove(request) }
    }
}
