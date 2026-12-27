package com.ege.newswidget

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Google's REST APIs with the service's own identity. No key file and no client library. */
internal class Google(val project: String, private val host: (String) -> String = { "https://$it.googleapis.com" },
                      private val metadata: String = "http://metadata.google.internal") {
    fun api(name: String) = host(name)

    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build()
    private val lock = ReentrantLock()
    private var token = ""
    private var expires = 0L

    private fun token(): String = lock.withLock {
        if (System.currentTimeMillis() < expires) return@withLock token
        val r = http.send(HttpRequest.newBuilder(URI("$metadata/computeMetadata/v1/instance/service-accounts/default/token"))
            .header("Metadata-Flavor", "Google").timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString())
        check(r.statusCode() == 200) { "token ${r.statusCode()}" }
        val o = JSONObject(r.body())
        token = o.getString("access_token")
        expires = System.currentTimeMillis() + (o.getLong("expires_in") - 120) * 1000
        token
    }

    fun send(method: String, url: String, body: String? = null): HttpResponse<String> =
        http.send(HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(8)).header("Authorization", "Bearer " + token())
            .header("Content-Type", "application/json; charset=utf-8")
            .method(method, body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody()).build(),
            HttpResponse.BodyHandlers.ofString())
}

/**
 * What the server remembers between checks: one small file in a bucket of its own. The service has no access to
 * Firestore, where the accounts are.
 */
internal class Store(private val google: Google, private val bucket: String, region: Region, private val revision: String = "") {
    private val name = "breaking_${region.name}.json"
    private var version = -1L
    /** True until this installed version has saved for the first time. */
    var updated = false
        private set
    /** What Öne çıkan and the categories remember. */
    var desk: JSONObject? = null
        private set

    /** Null when nothing was ever saved. */
    fun read(): MutableList<Told>? {
        val r = google.send("GET", "${google.api("storage")}/storage/v1/b/$bucket/o/$name?alt=media")
        if (r.statusCode() == 404) { version = 0L; return null }
        check(r.statusCode() == 200) { "state ${r.statusCode()}" }
        version = r.headers().firstValue("x-goog-generation").orElseThrow().toLong()
        // Before 27 December the file held only the list.
        val o = r.body().trim().let { if (it.startsWith("[")) JSONObject().put("told", JSONArray(it)) else JSONObject(it) }
        updated = o.optString("revision") != revision
        desk = o.optJSONObject("desk")
        return o.getJSONArray("told").mapTo(mutableListOf()) { Told.of(it as JSONObject) }
    }

    /** Saves before anything is sent. False when another copy of the server saved first: that one sends, this one doesn't. */
    fun save(told: List<Told>, desk: JSONObject): Boolean {
        val r = google.send("POST", "${google.api("storage")}/upload/storage/v1/b/$bucket/o?uploadType=media&name=$name&ifGenerationMatch=$version",
            JSONObject().put("revision", revision).put("told", JSONArray(told.map { it.json() })).put("desk", desk).toString())
        if (r.statusCode() == 412) return false
        check(r.statusCode() == 200) { "save ${r.statusCode()}" }
        version = JSONObject(r.body()).getString("generation").toLong()
        updated = false
        return true
    }
}

/** Sends to topics. The server never sees or stores a phone's address. */
internal class Push(private val google: Google, private val validateOnly: Boolean) {
    companion object {
        fun message(d: Decision): JSONObject {
            val topic = when (d.story.kind) {
                PushKind.BREAKING -> PushStory.topic(d.story.region, d.level!!)
                PushKind.HIGHLIGHT -> PushStory.highlights(d.story.region)
                PushKind.CATEGORY -> PushStory.subject(d.story.region, d.story.subject)
            }
            val m = JSONObject().put("data", JSONObject(d.story.data()))
                // Data only: the phone checks its owner's settings and shows the alert itself, or doesn't.
                .put("android", JSONObject().put("priority", "HIGH").put("ttl", "${d.story.kind.fresh / 1000}s"))
            // At night only to phones whose owner switched quiet nights off, so no phone wakes up to stay silent.
            return if (d.night) m.put("condition", "'$topic' in topics && '${PushStory.NIGHT}' in topics") else m.put("topic", topic)
        }
    }

    /** Three tries for a temporary fault. A message FCM accepted is never repeated. */
    fun send(d: Decision): String {
        val body = JSONObject().put("message", message(d)).put("validate_only", validateOnly)
        var last = ""
        for (wait in listOf(0L, 1_000L, 3_000L)) {
            Thread.sleep(wait)
            val r = try { google.send("POST", "${google.api("fcm")}/v1/projects/${google.project}/messages:send", body.toString()) }
                catch (_: java.net.http.HttpTimeoutException) { return "timeout" } // It may have gone out.
            val code = r.statusCode()
            if (code == 200) return "ok"
            last = "$code " + runCatching { JSONObject(r.body()).getJSONObject("error").getString("status") }.getOrDefault("")
            if (code != 429 && code < 500) break
        }
        return last
    }
}
