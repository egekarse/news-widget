package com.ege.newswidget

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/** The manifest disables eager Firebase provider. Initialise once,
 * after the local notice and terms gate, also on a worker-only process start. */
class PulseApp : Application() {
    private var started = false

    override fun onCreate() {
        super.onCreate()
        if (Decisions.current(this)) startServices()
    }

    @Synchronized internal fun startServices() {
        if (started) return
        FirebaseApp.initializeApp(this)
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        started = true
    }
}
