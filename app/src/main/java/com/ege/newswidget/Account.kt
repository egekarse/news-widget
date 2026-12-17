package com.ege.newswidget

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.File

/**
 * Optional sign-in with Google. Pulse works fully without it; signed in, the user's settings,
 * saved stories and what Pulse learned are kept in their own record, so a new phone gets them back.
 */
object Account {
    data class User(val email: String, val name: String)

    val user = MutableStateFlow<User?>(null)
    val lastSync = MutableStateFlow(0L)

    /** Settings that belong to this phone only, so they don't travel. */
    private val LOCAL_ONLY = setOf("notified", "alert_times", "battery_asked_at", "update_asked_for", "asked_notif", "last_seen", "last_digest_at", "digest_seen")

    private fun auth() = FirebaseAuth.getInstance()
    private fun doc(uid: String) = FirebaseFirestore.getInstance().collection("users").document(uid)

    fun refresh() {
        user.value = auth().currentUser?.let { User(it.email.orEmpty(), it.displayName.orEmpty()) }
    }

    /** Google's own account picker, then Firebase. Needs the activity's context. */
    suspend fun signIn(activity: Context) {
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(activity.getString(R.string.default_web_client_id))
            .setFilterByAuthorizedAccounts(false)
            .build()
        val result = CredentialManager.create(activity)
            .getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
        val c = result.credential
        check(c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Not a Google account" }
        val token = GoogleIdTokenCredential.createFrom(c.data).idToken
        auth().signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        refresh()
        // A new phone gets its settings back; a first sign-in saves this phone's.
        if (!restore(activity)) upload(activity)
    }

    fun signOut() {
        auth().signOut()
        refresh()
    }

    /** Deletes the user's record and account. Settings on this phone stay. */
    suspend fun delete(activity: Context) {
        val u = auth().currentUser ?: return
        doc(u.uid).delete().await()
        runCatching { u.delete().await() }.onFailure {
            // Firebase asks for a fresh sign-in before deleting an account: sign in again, then delete.
            signIn(activity)
            doc(u.uid).delete().await()
            auth().currentUser?.delete()?.await()
        }
        auth().signOut()
        refresh()
    }

    /** Saves this phone's settings to the user's record. */
    suspend fun upload(ctx: Context) {
        val u = auth().currentUser ?: return
        val prefs = ctx.appStore.data.first().asMap()
        val settings = JSONObject()
        prefs.forEach { (k, v) ->
            if (k.name in LOCAL_ONLY) return@forEach
            val tag = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; else -> "s" }
            settings.put(k.name, JSONObject().put("t", tag).put("v", v.toString()))
        }
        val learned = runCatching { File(ctx.filesDir, "interests.json").readText() }.getOrDefault("")
        val now = System.currentTimeMillis()
        doc(u.uid).set(
            mapOf("settings" to settings.toString(), "interests" to learned, "updatedAt" to now),
            SetOptions.merge(),
        ).await()
        lastSync.value = now
    }

    /** Puts the user's saved settings on this phone. False if there's nothing saved yet. */
    suspend fun restore(ctx: Context): Boolean {
        val u = auth().currentUser ?: return false
        val snap = doc(u.uid).get().await()
        val raw = snap.getString("settings") ?: return false
        val settings = JSONObject(raw)
        ctx.appStore.edit { p ->
            settings.keys().forEach { k ->
                if (k in LOCAL_ONLY) return@forEach
                val o = settings.getJSONObject(k)
                val v = o.getString("v")
                runCatching {
                    when (o.getString("t")) {
                        "b" -> p[booleanPreferencesKey(k)] = v.toBoolean()
                        "i" -> p[intPreferencesKey(k)] = v.toInt()
                        "l" -> p[longPreferencesKey(k)] = v.toLong()
                        "f" -> p[floatPreferencesKey(k)] = v.toFloat()
                        else -> p[stringPreferencesKey(k)] = v
                    }
                }
            }
        }
        snap.getString("interests")?.takeIf { it.isNotBlank() }?.let {
            File(ctx.filesDir, "interests.json").writeText(it)
            Interests.reload(ctx)
        }
        lastSync.value = snap.getLong("updatedAt") ?: System.currentTimeMillis()
        return true
    }
}
