package com.example

import android.app.Application
import com.example.core.KhizrAssistantRuntime

/**
 * Process-wide Application entry point for KHIZR.
 * Ensures core runtime singletons are initialized when launched from background broadcasts
 * or notification actions. App Check itself is initialized in MainActivity.onCreate(intent).
 */
class KhizrApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        KhizrAssistantRuntime.getInstance(this)
    }
}
