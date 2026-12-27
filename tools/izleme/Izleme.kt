package com.ege.newswidget

import java.io.File

/**
 * The news watch's commands (docs/HABER-IZLEME.md):
 *   topla <veri>                 read the feeds once and add them to the store
 */
fun main(args: Array<String>) {
    val data = File(args[1])
    when (args[0]) {
        "topla" -> {
            val now = System.currentTimeMillis()
            val store = Store(File(data, "kayit")).read(dayOf(now).minusDays(3), dayOf(now))
            val before = store.rows.size
            val round = collect(store, now)
            store.write(dayOf(now).minusDays(3))
            println("${hhmm(now)}: ${round.top.size} başlık Google'da, ${store.rows.size - before} yeni başlık, " +
                round.feeds.filter { it.error.isNotEmpty() }.joinToString(prefix = "okunamayan: ") { "${it.name} (${it.error})" })
            check(round.feeds.any { it.count > 0 }) { "Hiçbir kaynaktan haber alınamadı" }
        }
        else -> error("unknown command ${args[0]}")
    }
    System.exit(0)
}
