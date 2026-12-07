package com.example.smart

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.example.BuildConfig
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class InstalledAppInfo(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap? = null
)

data class DeviceTelemetryState(
    val mediaVolumePercent: Int = 50,
    val ringVolumePercent: Int = 50,
    val canWriteSystemSettings: Boolean = false,
    val brightnessPercent: Int = 50,
    val hasCoarseLocation: Boolean = false,
    val locationLabel: String = "Location permission not granted",
    val isDndPolicyGranted: Boolean = false,
    val isDndActive: Boolean = false,
    val hasFlashlight: Boolean = false,
    val isWifiEnabled: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isNotificationListenerEnabled: Boolean = false
)

/**
 * Permission-safe Android Intent & System API executor for Smart Features and Smart Actions.
 * Never fabricates sensor values or uses hidden APIs; delegates strictly to supported Android APIs & settings panels.
 */
object KhizrSmartActionsHelper {

    fun queryLaunchableApps(
        context: Context,
        includeIcons: Boolean = true
    ): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                mainIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        }

        return resolveInfos
            .asSequence()
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isEmpty()) return@mapNotNull null
                val appIcon = if (includeIcons) {
                    runCatching {
                        info.loadIcon(pm).toBitmap(width = 96, height = 96).asImageBitmap()
                    }.getOrNull()
                } else {
                    null
                }
                InstalledAppInfo(label = label, packageName = pkg, icon = appIcon)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
            .toList()
    }

    fun launchApp(context: Context, packageName: String): Result<Unit> {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return Result.failure(IllegalStateException("App ($packageName) is not launchable on this device."))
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

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
        val dndGranted = nm?.isNotificationPolicyAccessGranted == true
        val dndActive = (nm?.currentInterruptionFilter ?: android.app.NotificationManager.INTERRUPTION_FILTER_ALL) !=
            android.app.NotificationManager.INTERRUPTION_FILTER_ALL

        val hasFlash = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
        val wifiOn = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.WIFI_ON, 0) != 0
        }.getOrDefault(false)
        val btOn = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BLUETOOTH_ON, 0) != 0
        }.getOrDefault(false)

        val isA11yEnabled = BuildConfig.ENABLE_PERSONAL_DEVICE_ACCESS && (
            isAccessibilityServiceEnabledInSettings(context) ||
                KhizrAccessibilityBridge.state.value.isServiceConnected
            )
        val isNotifEnabled = BuildConfig.ENABLE_PERSONAL_DEVICE_ACCESS && (
            androidx.core.app.NotificationManagerCompat
                .getEnabledListenerPackages(context)
                .contains(context.packageName) ||
                KhizrNotificationBridge.isServiceConnected.value
            )

        return DeviceTelemetryState(
            mediaVolumePercent = ((mediaCur.toFloat() / mediaMax) * 100f).roundToInt().coerceIn(0, 100),
            ringVolumePercent = ((ringCur.toFloat() / ringMax) * 100f).roundToInt().coerceIn(0, 100),
            canWriteSystemSettings = canWrite,
            brightnessPercent = ((rawBrightness / 255f) * 100f).roundToInt().coerceIn(0, 100),
            hasCoarseLocation = hasLocation,
            locationLabel = locationText,
            isDndPolicyGranted = dndGranted,
            isDndActive = dndActive,
            hasFlashlight = hasFlash,
            isWifiEnabled = wifiOn,
            isBluetoothEnabled = btOn,
            isAccessibilityEnabled = isA11yEnabled,
            isNotificationListenerEnabled = isNotifEnabled
        )
    }

    fun isAccessibilityServiceEnabledInSettings(context: Context): Boolean {
        if (!BuildConfig.ENABLE_PERSONAL_DEVICE_ACCESS) return false
        val enabledServices = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull().orEmpty()
        val expectedComponent = "${context.packageName}/com.example.smart.KhizrAccessibilityService"
        val shortComponent = "${context.packageName}/.smart.KhizrAccessibilityService"
        return enabledServices.contains(expectedComponent, ignoreCase = true) ||
            enabledServices.contains(shortComponent, ignoreCase = true)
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

    fun adjustMediaVolumeByDelta(context: Context, deltaPercent: Int): DeviceTelemetryState {
        val current = readDeviceTelemetry(context).mediaVolumePercent
        return setMediaVolumePercent(context, (current + deltaPercent).coerceIn(0, 100))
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

    fun setDoNotDisturbEnabled(context: Context, enable: Boolean): Result<DeviceTelemetryState> {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            ?: return Result.failure(IllegalStateException("NotificationManager unavailable."))
        if (!nm.isNotificationPolicyAccessGranted) {
            return Result.failure(SecurityException("Allow Do Not Disturb access in Android Settings first."))
        }
        return runCatching {
            nm.setInterruptionFilter(
                if (enable) {
                    android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
                } else {
                    android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                }
            )
            readDeviceTelemetry(context)
        }
    }

    fun setTorchEnabled(context: Context, enable: Boolean): Result<Boolean> {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            return Result.failure(IllegalStateException("No camera flashlight hardware found on this device."))
        }
        val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
            ?: return Result.failure(IllegalStateException("CameraManager unavailable."))
        return runCatching {
            val torchId = camMgr.cameraIdList.firstOrNull { id ->
                val chars = camMgr.getCameraCharacteristics(id)
                val hasFlash = chars.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING)
                hasFlash && facing == android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
            } ?: camMgr.cameraIdList.firstOrNull { id ->
                camMgr.getCameraCharacteristics(id)
                    .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: error("No controllable torch camera ID found.")
            camMgr.setTorchMode(torchId, enable)
            enable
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

    fun openDndPolicySettings(context: Context): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openWifiPanel(context: Context): Result<Unit> = runCatching {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else {
            context.startActivity(
                Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openBluetoothSettings(context: Context): Result<Unit> = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openLocationSettings(context: Context): Result<Unit> = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openAirplaneModeSettings(context: Context): Result<Unit> = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openAccessibilitySettings(context: Context): Result<Unit> = runCatching {
        check(BuildConfig.ENABLE_PERSONAL_DEVICE_ACCESS) {
            "Accessibility service is excluded from the public Google Play release."
        }
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openNotificationListenerSettings(context: Context): Result<Unit> = runCatching {
        check(BuildConfig.ENABLE_PERSONAL_DEVICE_ACCESS) {
            "Notification listener is excluded from the public Google Play release."
        }
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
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
