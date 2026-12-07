package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckInit"

/**
 * Release-only Firebase App Check configuration backed by Google Play Integrity.
 * Contains zero DebugAppCheckProvider references or debug token storage helpers.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            PlayIntegrityAppCheckProviderFactory.getInstance()
        )
        Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed.")
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Play Integrity Firebase App Check", e)
    }
}

fun readDebugAppCheckSecret(context: Context): String? = null

fun ensureAndReadDebugAppCheckSecret(context: Context, onResult: (String?) -> Unit) {
    onResult(null)
}
