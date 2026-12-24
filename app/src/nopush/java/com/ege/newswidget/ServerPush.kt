package com.ege.newswidget

import android.content.Context

/** This build has no server alerts: nothing registers with Firebase Cloud Messaging. */
internal object ServerPush {
    @Suppress("UNUSED_PARAMETER") suspend fun sync(context: Context, s: AppSettings) = Unit
}
