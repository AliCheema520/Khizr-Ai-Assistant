package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

/**
 * Debug-only Firebase App Check setup for personal builds and AI Studio emulator testing.
 * Persists FIREBASE_APPCHECK_DEBUG_TOKEN synchronously before installing DebugAppCheckProviderFactory.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        if (!debugToken.isNullOrEmpty()) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            // Synchronous commit() is required so DebugAppCheckProviderFactory reads the secret immediately.
            prefs.edit()
                .putString(DEBUG_SECRET_KEY, debugToken)
                .commit()
            Log.d(TAG, "App Check debug secret configured successfully.")
        } else {
            Log.w(TAG, "No debug token found in Intent extra.")
        }

        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        Log.d(TAG, "DebugAppCheckProviderFactory installed.")
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Debug Firebase App Check", e)
    }
}

/**
 * Reads the locally persisted Firebase App Check debug secret in DEBUG builds.
 */
fun readDebugAppCheckSecret(context: Context): String? {
    return try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.w(TAG, "Unable to read App Check debug secret", e)
        null
    }
}

/**
 * Ensures DebugAppCheckProvider has generated its device secret (if no Intent extra was passed)
 * and delivers the secret string to [onResult].
 */
fun ensureAndReadDebugAppCheckSecret(context: Context, onResult: (String?) -> Unit) {
    val existing = readDebugAppCheckSecret(context)
    if (!existing.isNullOrBlank()) {
        onResult(existing)
        return
    }
    try {
        FirebaseAppCheck.getInstance()
            .getAppCheckToken(false)
            .addOnCompleteListener {
                onResult(readDebugAppCheckSecret(context))
            }
    } catch (e: Exception) {
        Log.w(TAG, "Unable to trigger App Check token lookup", e)
        onResult(readDebugAppCheckSecret(context))
    }
}
