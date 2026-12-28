package com.ege.newswidget

import android.content.Context
import kotlinx.coroutines.sync.withLock
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Optional sign-in with Google. Pulse works fully without it; signed in, the user's settings,
 * saved stories and what Pulse learned are kept in their own record, so a new phone gets them back.
 */
object Account {
    /** [verified]: Google accounts always; email accounts once the link in the email was opened. */
    data class User(val email: String, val name: String, val verified: Boolean)

    val user = MutableStateFlow<User?>(null)
    val lastSync = MutableStateFlow(0L)

    /** Settings that belong to this phone only, so they don't travel. */
    private val LOCAL_ONLY = setOf("app_text_size", "app_text_size_v2", "reader_scale_v2", "speaker", "alerts_from", "onboarded", "downloaded_daily", "read", "notified", "alert_times", "highlight_times", "topic_alerts", "sent_stories", "battery_asked_at", "update_asked_for", "update_asked_at", "asked_notif", "last_seen", "last_digest_at", "digest_seen")
    internal fun canSync(key: String) = key !in LOCAL_ONLY && key in settingTypes

    /**
     * A synced value as this version reads it: categories that no longer exist (KKTC, Dec 28) leave the list both
     * ways, so an older phone or the iPhone can't bring them back.
     */
    internal fun synced(key: String, value: String) =
        if (key == "topics") topicsOf(value)?.joinToString("\n") ?: value else value

    private fun auth() = FirebaseAuth.getInstance()
    private fun doc(uid: String) = FirebaseFirestore.getInstance().collection("users").document(uid)

    fun refresh() {
        // A silent anonymous sign-in (used only to share AI summaries) isn't an account.
        user.value = auth().currentUser?.takeUnless { it.isAnonymous }?.let { u ->
            User(u.email.orEmpty(), u.displayName.orEmpty(), u.isEmailVerified || u.providerData.any { it.providerId == "google.com" })
        }
    }

    /** Google's own account picker, then Firebase. Needs the activity's context. */
    private suspend fun googleCredential(activity: Context): com.google.firebase.auth.AuthCredential {
        val option = GetSignInWithGoogleOption.Builder(
            activity.getString(R.string.default_web_client_id)
        ).build()
        val result = CredentialManager.create(activity)
            .getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
        val c = result.credential
        check(c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Not a Google account" }
        val token = GoogleIdTokenCredential.createFrom(c.data).idToken
        return GoogleAuthProvider.getCredential(token, null)
    }

    // The Firebase exchange itself creates a user on first sign-in. Both entry points
    // require the same confirmation before the picker and before this exchange.
    internal suspend fun signIn(activity: Context, agreement: AccountAgreement) {
        val result = auth().signInWithCredential(googleCredential(activity)).await()
        recordRegistration(activity, result, agreement)
        refresh()
        // A new phone gets its settings back; a first sign-in saves this phone's.
        sync(activity, signingIn = true)
    }

    // Local receipt only. Do not add identity fields to shared or synced data.
    private fun recordRegistration(ctx: Context, result: com.google.firebase.auth.AuthResult, agreement: AccountAgreement) {
        if (result.additionalUserInfo?.isNewUser != true) return
        Decisions.prefs(ctx).edit().putString(receipt(checkNotNull(result.user).uid),
            JSONObject(agreement.fields()).toString()).apply()
    }

    private fun receipt(uid: String) = (if (testDistribution) "test_registration_" else "registration_") + uid

    /** A password must be 8+ characters with both letters and numbers. */
    fun strong(p: String) = p.length >= 8 && p.any { it.isLetter() } && p.any { it.isDigit() }

    /** Email and password sign-in. Nothing syncs until the address is confirmed. */
    suspend fun signInEmail(ctx: Context, email: String, password: String) {
        auth().signInWithEmailAndPassword(email.trim(), password).await()
        refresh()
        if (user.value?.verified == true) sync(ctx, signingIn = true)
    }

    // A request stores only the address and send time locally. Never persist passwords or link credentials.
    private const val HOST = "pulse-9353c.firebaseapp.com"
    private fun pending(ctx: Context) = ctx.getSharedPreferences("pending_registration", Context.MODE_PRIVATE)
    val registrationEmail = MutableStateFlow<String?>(null)
    val registrationLink = MutableStateFlow<String?>(null)

    fun loadRegistration(ctx: Context) {
        val prefs = pending(ctx)
        if (auth().currentUser?.isAnonymous == false ||
            System.currentTimeMillis() - prefs.getLong("sent", 0L) !in 0L..86_400_000L) {
            leaveRegistration(ctx)
        } else registrationEmail.value = prefs.getString("email", null)
    }

    fun leaveRegistration(ctx: Context) {
        pending(ctx).edit().clear().apply()
        registrationLink.value = null
        registrationEmail.value = null
    }

    suspend fun sendRegistration(ctx: Context, address: String) {
        val email = address.trim()
        val action = com.google.firebase.auth.ActionCodeSettings.newBuilder()
            .setUrl("https://$HOST/finishSignup")
            .setHandleCodeInApp(true)
            .setAndroidPackageName(ctx.packageName, false, null)
            .build()
        auth().sendSignInLinkToEmail(email, action).await()
        pending(ctx).edit().putString("email", email).putLong("sent", System.currentTimeMillis()).apply()
        registrationLink.value = null
        registrationEmail.value = email
    }

    internal fun isRegistrationUrl(link: String): Boolean = runCatching {
        val uri = java.net.URI(link)
        uri.scheme == "https" && uri.rawAuthority == HOST &&
            uri.rawPath in setOf("/__/auth/links", "/__/auth/action") && !uri.rawQuery.isNullOrBlank()
    }.getOrDefault(false)

    fun receiveRegistration(link: String): Boolean {
        if (registrationEmail.value == null || auth().currentUser?.isAnonymous == false ||
            !isRegistrationUrl(link) || !runCatching { auth().isSignInWithEmailLink(link) }.getOrDefault(false)) return false
        registrationLink.value = link
        return true
    }

    internal suspend fun finishRegistration(ctx: Context, name: String, password: String, agreement: AccountAgreement) {
        val email = checkNotNull(registrationEmail.value)
        val link = checkNotNull(registrationLink.value)
        require(strong(password) && name.isNotBlank())
        // Firebase validates the single-use link before creating an identity.
        check(auth().currentUser?.isAnonymous != false)
        val result = try { auth().signInWithEmailLink(email, link).await() }
        catch (e: com.google.firebase.auth.FirebaseAuthInvalidCredentialsException) {
            registrationLink.value = null
            throw e
        }
        val u = checkNotNull(result.user)
        try {
            check(u.isEmailVerified)
            recordRegistration(ctx, result, agreement)
            if (result.additionalUserInfo?.isNewUser == true) {
                u.updatePassword(password).await()
                u.updateProfile(com.google.firebase.auth.UserProfileChangeRequest.Builder()
                    .setDisplayName(name.trim()).build()).await()
            }
        } finally {
            leaveRegistration(ctx)
            refresh()
        }
        sync(ctx, signingIn = true)
    }

    /** After the user opened the link: checks again and starts syncing. */
    suspend fun checkVerified(ctx: Context): Boolean {
        auth().currentUser?.reload()?.await()
        refresh()
        if (user.value?.verified == true) { sync(ctx, signingIn = true); return true }
        return false
    }

    suspend fun resendVerification() { auth().currentUser?.sendEmailVerification()?.await() }

    /** Firebase emails a link to set a new password. */
    suspend fun resetPassword(email: String) {
        auth().sendPasswordResetEmail(email.trim()).await()
    }

    /** Errors that mean the sign-in method isn't set up on our side, not a problem with the person's phone. */
    internal val SETUP_ERRORS = setOf(
        "ERROR_OPERATION_NOT_ALLOWED", "ERROR_UNAUTHORIZED_DOMAIN", "ERROR_INVALID_CONTINUE_URI",
        "ERROR_MISSING_CONTINUE_URI", "ERROR_INVALID_HOSTING_LINK_DOMAIN", "ERROR_INVALID_DYNAMIC_LINK_DOMAIN",
        "ERROR_MISSING_ANDROID_PACKAGE_NAME", "ERROR_APP_NOT_AUTHORIZED", "ERROR_INTERNAL_ERROR",
    )

    /** A plain reason for a failed sign-in, as a string resource. */
    fun reason(e: Throwable): Int = when (e) {
        is com.google.firebase.auth.FirebaseAuthWeakPasswordException -> R.string.err_weak_password
        is com.google.firebase.auth.FirebaseAuthUserCollisionException -> R.string.err_email_used
        is com.google.firebase.auth.FirebaseAuthInvalidCredentialsException -> R.string.err_wrong_login
        is com.google.firebase.auth.FirebaseAuthInvalidUserException -> R.string.err_wrong_login
        is com.google.firebase.FirebaseTooManyRequestsException -> R.string.err_too_many
        is com.google.firebase.FirebaseNetworkException -> R.string.err_network
        is com.google.firebase.auth.FirebaseAuthException ->
            if (e.errorCode in SETUP_ERRORS) R.string.err_unavailable else R.string.account_failed
        else -> R.string.account_failed
    }

    fun signOut() {
        auth().signOut()
        lastSync.value = 0L
        refresh()
    }

    private val writes = kotlinx.coroutines.sync.Mutex()
    private fun usesGoogle(u: com.google.firebase.auth.FirebaseUser) =
        u.providerData.any { it.providerId == "google.com" }

    fun needsPassword() = auth().currentUser?.let { !usesGoogle(it) } == true

    /** Verify the original user before modifying either record. Never sign in as a different user. */
    internal class DeletionProof(val uid: String, val issuedAt: Long)

    internal suspend fun verifyDeletion(activity: Context, password: String, email: String): DeletionProof {
        val u = checkNotNull(auth().currentUser)
        check(!u.isAnonymous && u.email == email)
        val credential = if (usesGoogle(u)) googleCredential(activity)
            else com.google.firebase.auth.EmailAuthProvider.getCredential(checkNotNull(u.email), password)
        u.reauthenticate(credential).await()
        return DeletionProof(u.uid, android.os.SystemClock.elapsedRealtime())
    }

    private fun deletionKey(uid: String) = "deleting_$uid"

    internal fun deletionPending(ctx: Context): Boolean {
        val uid = auth().currentUser?.uid ?: return false
        return Decisions.prefs(ctx).getBoolean(deletionKey(uid), false)
    }

    internal suspend fun delete(ctx: Context, proof: DeletionProof) {
        writes.withLock {
            val u = checkNotNull(auth().currentUser)
            val state = Decisions.prefs(ctx)
            // A process death or disconnect must not let sync recreate users/{uid}.
            completeDeletion(proof, u.uid, u.isAnonymous, android.os.SystemClock.elapsedRealtime(),
                pause = { withContext(Dispatchers.IO) {
                    state.edit().putBoolean(deletionKey(u.uid), true).commit()
                } },
                removeData = { doc(u.uid).delete().await() },
                removeIdentity = { u.delete().await() },
                finish = {
                    state.edit().remove(receipt(u.uid)).remove(deletionKey(u.uid)).apply()
                    lastSync.value = 0L
                    refresh()
                })
        }
    }

    internal suspend fun completeDeletion(
        proof: DeletionProof, uid: String, anonymous: Boolean, now: Long,
        pause: suspend () -> Boolean, removeData: suspend () -> Unit,
        removeIdentity: suspend () -> Unit, finish: () -> Unit,
    ) {
        check(!anonymous && uid == proof.uid && now - proof.issuedAt in 0L..120_000L)
        check(pause())
        removeData()
        removeIdentity()
        finish()
    }

    /** An interrupted first restore must retry before a delayed save can overwrite cloud settings. */
    suspend fun sync(ctx: Context, signingIn: Boolean = false) {
        val u = auth().currentUser ?: return
        if (u.isAnonymous || !u.isEmailVerified && !usesGoogle(u)) return
        val state = ctx.getSharedPreferences("account_sync", Context.MODE_PRIVATE)
        if (signingIn) state.edit().putBoolean("restore_first", true).remove("uploaded_${u.uid}").apply()
        writes.withLock {
            check(auth().currentUser?.uid == u.uid)
            if (deletionPending(ctx)) return@withLock
            if (state.getBoolean("restore_first", false)) {
                val restored = withContext(Dispatchers.IO) {
                    val found = restore(ctx, u.uid)
                    check(auth().currentUser?.uid == u.uid)
                    state.edit().remove("restore_first").apply()
                    found
                }
                if (restored) return@withLock
            }
            withContext(Dispatchers.IO) { upload(ctx, u.uid, state) }
        }
    }

    private suspend fun upload(ctx: Context, uid: String, state: android.content.SharedPreferences) {
        val prefs = ctx.appStore.data.first().asMap()
        // Settings this version no longer reads (countries, line spacing, daily download) stay in the account as they
        // were, so a second phone on an older version keeps them: start from what the account holds.
        val held = state.getString("remote_$uid", null) ?: runCatching {
            doc(uid).get(com.google.firebase.firestore.Source.SERVER).await().getString("settings")
        }.getOrNull()
        val settings = JSONObject()
        held?.let { raw -> runCatching { JSONObject(raw) }.getOrNull() }?.let { old ->
            old.keys().forEach { k -> if (!canSync(k)) settings.put(k, old.get(k)) }
        }
        prefs.forEach { (k, v) ->
            if (!canSync(k.name)) return@forEach
            val tag = settingTypes.getValue(k.name)
            settings.put(k.name, JSONObject().put("t", tag).put("v", synced(k.name, v.toString())))
        }
        val learned = Interests.snapshot(ctx)
        // Most changes are local-only (read marks, notification times): skip the write when nothing synced changed.
        val fingerprint = (settings.toString() + "|" + learned.toString()).hashCode()
        if (state.getInt("uploaded_$uid", 0) == fingerprint && state.contains("uploaded_$uid")) return
        val now = System.currentTimeMillis()
        check(auth().currentUser?.uid == uid)
        doc(uid).set(
            mapOf("settings" to settings.toString(), "interests" to learned, "updatedAt" to now),
            SetOptions.merge(),
        ).await()
        if (auth().currentUser?.uid == uid) lastSync.value = now
        state.edit().putInt("uploaded_$uid", fingerprint).putString("remote_$uid", settings.toString()).apply()
    }

    /** Puts the user's saved settings on this phone. False if there's nothing saved yet. */
    private suspend fun restore(ctx: Context, uid: String): Boolean {
        val snap = doc(uid).get(com.google.firebase.firestore.Source.SERVER).await()
        check(auth().currentUser?.uid == uid)
        val raw = snap.getString("settings") ?: return false
        val settings = JSONObject(raw)
        ctx.getSharedPreferences("account_sync", Context.MODE_PRIVATE).edit().putString("remote_$uid", raw).apply()
        ctx.appStore.edit { p ->
            check(auth().currentUser?.uid == uid)
            settings.keys().forEach { k ->
                if (!canSync(k)) return@forEach
                val o = settings.optJSONObject(k) ?: return@forEach
                if (o.optString("t") != settingTypes[k] || o.isNull("v")) return@forEach
                val v = o.getString("v")
                runCatching {
                    when (o.getString("t")) {
                        "b" -> p[booleanPreferencesKey(k)] = v.toBooleanStrict()
                        "i" -> p[intPreferencesKey(k)] = v.toInt()
                        "l" -> p[longPreferencesKey(k)] = v.toLong()
                        "s" -> p[stringPreferencesKey(k)] = synced(k, v)
                        else -> Unit
                    }
                }
            }
        }
        snap.getString("interests")?.takeIf { it.isNotBlank() }?.let {
            check(auth().currentUser?.uid == uid)
            Interests.restore(ctx, it)
        }
        lastSync.value = snap.getLong("updatedAt") ?: System.currentTimeMillis()
        return true
    }
}

/** At most [limit] tries in any [windowMs]; beyond that, wait until the oldest try leaves the window. */
internal class AttemptWindow(private val limit: Int = 5, private val windowMs: Long = 60_000L) {
    private val times = ArrayDeque<Long>()

    fun waitFor(now: Long): Long {
        prune(now)
        return if (times.size < limit) 0L else times.first() + windowMs - now
    }

    fun record(now: Long) {
        prune(now)
        times.addLast(now)
    }

    private fun prune(now: Long) {
        while (times.isNotEmpty() && now - times.first() >= windowMs) times.removeFirst()
    }
}
