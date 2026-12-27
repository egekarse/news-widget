package com.ege.newswidget

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck

/** The manifest disables eager Firebase provider. Initialise once,
 * after the local notice and terms gate, also on a worker-only process start. */
class PulseApp : Application(), coil.ImageLoaderFactory {
    override fun newImageLoader(): coil.ImageLoader = Pictures.loader(this)

    companion object { const val AI_APP = "gozet-ai" }

    private var started = false

    override fun onCreate() {
        super.onCreate()
        ScreenClass.narrow = resources.configuration.smallestScreenWidthDp < 400
        Demo.content = Distribution.demo(this)
        if (Decisions.current(this)) startServices()
    }

    @Synchronized internal fun startServices() {
        if (started) return
        FirebaseApp.initializeApp(this)
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(Distribution.appCheck())
        // Gemini runs in its own Firebase project without billing (gozet-ai), so it stays on the free tier.
        // Accounts, sync and the shared summary cache stay in pulse-9353c. These values are public client config.
        val ai = FirebaseApp.initializeApp(this, com.google.firebase.FirebaseOptions.Builder()
            .setProjectId("gozet-ai")
            .setApplicationId("1:781777314023:android:60b00c1789149fe1b68242")
            .setApiKey("AIzaSyAVKrzUK6pMeMNHG4lJ7h6MvfYhbZQNYeg")
            .setGcmSenderId("781777314023")
            .build(), AI_APP)
        FirebaseAppCheck.getInstance(ai).installAppCheckProviderFactory(Distribution.appCheck())
        started = true
    }
}
