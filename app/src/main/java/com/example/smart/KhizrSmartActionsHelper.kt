package com.example.smart

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

data class DeviceTelemetryState(
    val mediaVolumePercent: Int = 50,
    val ringVolumePercent: Int = 50,
    val canWriteSystemSettings: Boolean = false,
    val brightnessPercent: Int = 50,
    val hasCoarseLocation: Boolean = false,
    val locationLabel: String = "Location permission not granted"
)

/**
 * Permission-safe Android Intent & System API executor for Smart Features and Smart Actions.
 * Never fabricates weather or sensor values; delegates to actual Android Intents and system managers.
 */
object KhizrSmartActionsHelper {

    fun queryLaunchableApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        return resolveInfos
            .asSequence()
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isEmpty()) return@mapNotNull null
                InstalledAppInfo(label = label, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
            .toList()
    }

    fun launchApp(context: Context, packageName: String): Result<Unit> {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return Result.failure(IllegalStateException("App is not launchable on this device."))
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(launchIntent) }
    }

    fun openWebSearch(context: Context, query: String): Result<Unit> {
        val trimmed = query.trim().ifBlank { "latest news" }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra("query", trimmed)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (webSearchIntent.resolveActivity(context.packageManager) != null) {
            return runCatching { context.startActivity(webSearchIntent) }
        }
        val browserIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(browserIntent) }
    }

    fun openCalendarReminder(
        context: Context,
        title: String,
        description: String = ""
    ): Result<Unit> {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.trim().ifBlank { "KHIZR Reminder" })
            if (description.isNotBlank()) {
                putExtra(CalendarContract.Events.DESCRIPTION, description.trim())
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }
    }

    fun openMapsLocation(context: Context, query: String): Result<Unit> {
        val clean = query.trim().ifBlank { "current location" }
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (geoIntent.resolveActivity(context.packageManager) != null) {
            return runCatching { context.startActivity(geoIntent) }
        }
        val webMaps = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://maps.google.com/?q=$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(webMaps) }
    }

    fun readDeviceTelemetry(context: Context): DeviceTelemetryState {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mediaMax = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val mediaCur = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7
        val ringMax = audio?.getStreamMaxVolume(AudioManager.STREAM_RING)?.coerceAtLeast(1) ?: 7
        val ringCur = audio?.getStreamVolume(AudioManager.STREAM_RING) ?: 4

        val canWrite = Settings.System.canWrite(context)
        val rawBrightness = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128).coerceIn(0, 255)

        val hasLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val locationText = if (hasLocation) {
            readLastKnownCoarseLocationText(context)
        } else {
            "Permission not granted (optional)"
        }

        return DeviceTelemetryState(
            mediaVolumePercent = ((mediaCur.toFloat() / mediaMax) * 100f).roundToInt().coerceIn(0, 100),
            ringVolumePercent = ((ringCur.toFloat() / ringMax) * 100f).roundToInt().coerceIn(0, 100),
            canWriteSystemSettings = canWrite,
            brightnessPercent = ((rawBrightness / 255f) * 100f).roundToInt().coerceIn(0, 100),
            hasCoarseLocation = hasLocation,
            locationLabel = locationText
        )
    }

    fun setMediaVolumePercent(context: Context, percent: Int): DeviceTelemetryState {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio != null) {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = ((percent.coerceIn(0, 100) / 100f) * max).roundToInt().coerceIn(0, max)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
        return readDeviceTelemetry(context)
    }

    fun setRingVolumePercent(context: Context, percent: Int): DeviceTelemetryState {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio != null) {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
            val target = ((percent.coerceIn(0, 100) / 100f) * max).roundToInt().coerceIn(0, max)
            audio.setStreamVolume(AudioManager.STREAM_RING, target, 0)
        }
        return readDeviceTelemetry(context)
    }

    fun setSystemBrightnessPercent(context: Context, percent: Int): Result<DeviceTelemetryState> {
        if (!Settings.System.canWrite(context)) {
            return Result.failure(SecurityException("Allow Modify System Settings to adjust screen brightness."))
        }
        return runCatching {
            val target = ((percent.coerceIn(5, 100) / 100f) * 255f).roundToInt().coerceIn(10, 255)
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                target
            )
            readDeviceTelemetry(context)
        }
    }

    fun openModifyWriteSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    @Suppress("MissingPermission")
    private fun readLastKnownCoarseLocationText(context: Context): String {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return "Location service unavailable"
        val loc = runCatching {
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        }.getOrNull()
        return if (loc != null) {
            String.format(Locale.US, "Lat %.4f, Lon %.4f", loc.latitude, loc.longitude)
        } else {
            "Permission granted • No cached fix yet (open Maps to pinpoint)"
        }
    }
}
