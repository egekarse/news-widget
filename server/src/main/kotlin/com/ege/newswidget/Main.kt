package com.ege.newswidget

import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import java.net.InetSocketAddress

/** Cloud Run calls POST /check on a schedule. Only the scheduler's identity may, which Cloud Run enforces before the call gets here. */
internal fun serve(checker: Checker, port: Int): HttpServer {
    val server = HttpServer.create(InetSocketAddress(port), 0)
    // Platform threads. A virtual thread that waits while holding a lock keeps the only carrier of a one-processor
    // service busy, and the feeds' own virtual threads never start.
    server.executor = java.util.concurrent.Executors.newFixedThreadPool(2)
    server.createContext("/") { x ->
        val (code, body) = when {
            x.requestURI.path != "/check" || x.requestMethod != "POST" -> 404 to JSONObject()
            else -> try { 200 to checker.check().also { println(it.put("message", "check")) } }
            catch (e: Exception) {
                println(JSONObject().put("severity", "ERROR").put("message", "check failed: ${e.javaClass.simpleName} ${e.message}"))
                500 to JSONObject()
            }
        }
        val bytes = body.toString().toByteArray()
        x.sendResponseHeaders(code, bytes.size.toLong()); x.responseBody.use { it.write(bytes) }
    }
    server.start()
    return server
}

private fun serve() {
    val google = Google(System.getenv("PROJECT") ?: error("PROJECT is not set"))
    val mode = Mode.entries.find { it.name == System.getenv("MODE") } ?: Mode.LISTEN
    val region = Region.TURKIYE
    val highlights = System.getenv("HIGHLIGHTS") == "on"; val categories = System.getenv("CATEGORIES") == "on"
    serve(Checker(region, mode, System.getenv("FAST_RULE") == "on", Store(google, System.getenv("BUCKET") ?: error("BUCKET is not set"), region, System.getenv("K_REVISION").orEmpty()), Push(google, mode == Mode.VALIDATE),
        // Öne çıkan and the chosen categories are switched on by kur.sh.
        sources = Sources(region, categories), desk = if (highlights || categories) Desk(region, highlights) else null),
        System.getenv("PORT")?.toInt() ?: 8080)
}

fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        null -> serve()
        "listen" -> { Listen.run(args[1].toInt(), args[2].toInt(), java.io.File(args[3]), args.getOrNull(4) == "categories"); System.exit(0) }
        "replay" -> Replay.run(Replay.read(args[1]), Replay.read(args[2]), args.getOrNull(3)?.toInt() ?: 24)
        "day" -> Replay.day(java.io.File(args[1]), args[2])
        "groups" -> {
            val top = Replay.read(args[1]); val all = Replay.read(args[2])
            Breaking.cluster((top + all).distinctBy { it.link }.filter { it.time > 0 && !Gundem.filler(Breaking.cleanTitle(it.title)) }.sortedBy { it.time }, true)
                .filter { Gundem.sourceCount(it) >= 3 }.sortedBy { it.first().time }.forEach { g ->
                    println("--- ${Gundem.sourceCount(g)} kaynak, ${Replay.time(g.minOf { it.time })} – ${Replay.time(g.maxOf { it.time })}")
                    g.forEach { println("   ${Replay.time(it.time)} ${it.source}${if (it.link in top.map { t -> t.link }) "*" else ""} | ${it.title}") }
                }
        }
        else -> error("unknown")
    }
}
