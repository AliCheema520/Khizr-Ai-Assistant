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

@Volatile
private var isProviderInstalled = false

/**
 * Debug-only Firebase App Check setup for personal builds and AI Studio emulator testing.
 * - Persists FIREBASE_APPCHECK_DEBUG_TOKEN synchronously ONLY when a new non-blank extra is supplied.
 * - Never overwrites or clears an already-persisted debug secret when an Intent lacks the extra.
 * - Installs DebugAppCheckProviderFactory once per process to avoid repeated re-initialization.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appCtx = context.applicationContext
        if (FirebaseApp.getApps(appCtx).isEmpty()) {
            FirebaseApp.initializeApp(appCtx)
        }

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = appCtx.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )

        val incomingToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
        if (!incomingToken.isNullOrEmpty()) {
            val currentToken = prefs.getString(DEBUG_SECRET_KEY, null)?.trim()
            if (currentToken != incomingToken) {
                // Synchronous commit() ensures DebugAppCheckProviderFactory reads the latest secret immediately.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, incomingToken)
                    .commit()
                Log.d(TAG, "App Check debug secret updated from launch Intent.")
            }
        } else if (prefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()) {
            Log.d(TAG, "No persisted debug token yet; DebugAppCheckProvider will generate one once.")
        }

        if (!isProviderInstalled) {
            synchronized(TAG) {
                if (!isProviderInstalled) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    isProviderInstalled = true
                    Log.d(TAG, "DebugAppCheckProviderFactory installed.")
                }
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Debug Firebase App Check", e)
    }
}

fun getAppCheckModeLabel(): String = "Debug App Check (one-time sideload registration; not an API key)"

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
