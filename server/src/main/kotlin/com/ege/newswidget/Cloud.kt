package com.ege.newswidget

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant

/** Google's REST APIs with the service's own identity. No key file and no client library. */
internal class Google(val project: String) {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build()
    private var token = ""
    private var expires = 0L

    @Synchronized private fun token(): String {
        if (System.currentTimeMillis() < expires) return token
        val r = http.send(HttpRequest.newBuilder(URI("http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token"))
            .header("Metadata-Flavor", "Google").timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString())
        check(r.statusCode() == 200) { "token ${r.statusCode()}" }
        val o = JSONObject(r.body())
        token = o.getString("access_token")
        expires = System.currentTimeMillis() + (o.getLong("expires_in") - 120) * 1000
        return token
    }

    fun call(method: String, url: String, body: JSONObject? = null): Pair<Int, JSONObject> {
        val r = http.send(HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(8)).header("Authorization", "Bearer " + token())
            .header("Content-Type", "application/json; charset=utf-8")
            .method(method, body?.let { HttpRequest.BodyPublishers.ofString(it.toString()) } ?: HttpRequest.BodyPublishers.noBody()).build(),
            HttpResponse.BodyHandlers.ofString())
        return r.statusCode() to runCatching { JSONObject(r.body()) }.getOrDefault(JSONObject())
    }
}

/** What the server remembers between checks, and the list of what it chose. Clients can't read either (firestore.rules). */
internal class Store(private val google: Google, region: Region) {
    private val root = "projects/${google.project}/databases/(default)/documents"
    private val api = "https://firestore.googleapis.com/v1"
    private val doc = "$root/server/breaking_${region.name}"
    private var version = ""

    class State(val told: MutableList<Told>, val paused: Boolean, val fresh: Boolean)

    fun read(): State {
        val (code, body) = google.call("GET", "$api/$doc")
        if (code == 404) { version = ""; return State(mutableListOf(), paused = false, fresh = true) }
        check(code == 200) { "state $code" }
        version = body.getString("updateTime")
        val f = body.optJSONObject("fields") ?: JSONObject()
        val raw = f.optJSONObject("told")?.optString("stringValue").orEmpty()
        return State(if (raw.isBlank()) mutableListOf() else JSONArray(raw).mapTo(mutableListOf()) { Told.of(it as JSONObject) },
            f.optJSONObject("paused")?.optBoolean("booleanValue") == true, fresh = raw.isBlank())
    }

    /** Saves before anything is sent. False when another copy of the server saved first: that one sends, this one doesn't. */
    fun save(told: List<Told>, log: List<Pair<String, JSONObject>>, now: Long): Boolean {
        fun str(s: String) = JSONObject().put("stringValue", s)
        val state = JSONObject().put("update", JSONObject().put("name", doc).put("fields", JSONObject()
                .put("told", str(JSONArray(told.map { it.json() }).toString()))
                .put("at", JSONObject().put("timestampValue", Instant.ofEpochMilli(now).toString()))))
            // "paused" is changed by hand in the console; never overwrite it.
            .put("updateMask", JSONObject().put("fieldPaths", JSONArray(listOf("told", "at"))))
            .put("currentDocument", if (version.isEmpty()) JSONObject().put("exists", false) else JSONObject().put("updateTime", version))
        val rows = log.map { (id, entry) ->
            val fields = JSONObject()
            for (k in entry.keySet()) fields.put(k, when (val v = entry.get(k)) {
                is Boolean -> JSONObject().put("booleanValue", v)
                is Number -> JSONObject().put("integerValue", v.toString())
                else -> str(v.toString())
            })
            fields.put("at", JSONObject().put("timestampValue", Instant.ofEpochMilli(now).toString()))
            JSONObject().put("update", JSONObject().put("name", "$root/server_alerts/$id").put("fields", fields))
        }
        val (code, body) = google.call("POST", "$api/$root:commit", JSONObject().put("writes", JSONArray(listOf(state) + rows)))
        if (code == 409 || code == 400 && body.toString().contains("FAILED_PRECONDITION")) return false
        check(code == 200) { "save $code" }
        version = body.getJSONArray("writeResults").getJSONObject(0).optString("updateTime").ifBlank { body.getString("commitTime") }
        return true
    }
}

/** Sends to topics. The server never sees or stores a phone's address. */
internal class Push(private val google: Google, private val validateOnly: Boolean) {
    companion object {
        fun message(d: Decision): JSONObject {
            val topic = PushStory.topic(d.story.region, d.level)
            val m = JSONObject().put("data", JSONObject(d.story.data()))
                // Data only: the phone checks its owner's settings and shows the alert itself, or doesn't.
                .put("android", JSONObject().put("priority", "HIGH").put("ttl", "${PushStory.FRESH / 1000}s"))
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
            val (code, answer) = try { google.call("POST", "https://fcm.googleapis.com/v1/projects/${google.project}/messages:send", body) }
                catch (_: java.net.http.HttpTimeoutException) { return "timeout" } // It may have gone out.
            if (code == 200) return "ok"
            last = "$code " + answer.optJSONObject("error")?.optString("status")
            if (code != 429 && code < 500) break
        }
        return last
    }
}
