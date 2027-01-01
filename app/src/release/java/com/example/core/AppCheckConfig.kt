package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckInit"

@Volatile
private var isProviderInstalled = false

/**
 * Release-only Firebase App Check configuration backed by Google Play Integrity.
 * Contains zero DebugAppCheckProvider references or debug token storage helpers.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appCtx = context.applicationContext
        if (FirebaseApp.getApps(appCtx).isEmpty()) {
            FirebaseApp.initializeApp(appCtx)
        }
        if (!isProviderInstalled) {
            synchronized(TAG) {
                if (!isProviderInstalled) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        PlayIntegrityAppCheckProviderFactory.getInstance()
                    )
                    isProviderInstalled = true
                    Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed.")
                }
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Play Integrity Firebase App Check", e)
    }
}

fun getAppCheckModeLabel(): String = "Google Play Integrity"

fun readDebugAppCheckSecret(context: Context): String? = null

fun ensureAndReadDebugAppCheckSecret(context: Context, onResult: (String?) -> Unit) {
    onResult(null)
}
