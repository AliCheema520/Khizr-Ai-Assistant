package com.example.smart

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.content.IntentFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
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
    val batteryPercent: Int = -1,
    val isBatteryCharging: Boolean = false,
    val batteryTempCelsius: Float? = null,
    val freeStorageGb: Double = 0.0,
    val totalStorageGb: Double = 0.0,
    val networkStatusLabel: String = "Checking…"
)

/**
 * Permission-safe Android Intent & System API executor for Smart Features and Smart Actions.
 * Uses official Android Intents, deep links, and standard system settings APIs with zero
 * AccessibilityService or NotificationListenerService access.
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

    fun openYouTubeSearch(context: Context, query: String): Result<Unit> {
        val clean = query.trim().ifBlank { "trending videos" }
        val ytSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra(SearchManager.QUERY, clean)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (ytSearchIntent.resolveActivity(context.packageManager) != null) {
            return runCatching { context.startActivity(ytSearchIntent) }
        }
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val webYtIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(webYtIntent) }
    }

    fun openPlayStoreSearch(context: Context, query: String): Result<Unit> {
        val clean = query.trim().ifBlank { "apps" }
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://search?q=$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (marketIntent.resolveActivity(context.packageManager) != null) {
            return runCatching { context.startActivity(marketIntent) }
        }
        val webPlayIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/search?q=$encoded&c=apps")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(webPlayIntent) }
    }

    fun openWhatsAppDraft(context: Context, message: String): Result<Unit> {
        val clean = message.trim()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val waUri = if (clean.isNotEmpty()) {
            "https://wa.me/?text=$encoded"
        } else {
            "https://wa.me/"
        }
        val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(waUri)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (waIntent.resolveActivity(context.packageManager) != null) {
            return runCatching { context.startActivity(waIntent) }
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, clean)
        }
        val chooser = Intent.createChooser(shareIntent, "Send draft message").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(chooser) }
    }

    fun openWhatsAppChatForContact(
        context: Context,
        phoneNumber: String,
        initialMessage: String = ""
    ): Result<Unit> {
        val waDigits = KhizrContactResolver.normalizePhoneForWhatsApp(phoneNumber)
        if (waDigits.length < 5) {
            return Result.failure(IllegalArgumentException("Contact does not have a valid phone number for WhatsApp."))
        }
        val cleanMsg = initialMessage.trim()
        val encodedMsg = if (cleanMsg.isNotEmpty()) URLEncoder.encode(cleanMsg, "UTF-8") else ""
        val uriString = buildString {
            append("https://api.whatsapp.com/send?phone=").append(waDigits)
            if (encodedMsg.isNotEmpty()) {
                append("&text=").append(encodedMsg)
            }
        }
        val uri = Uri.parse(uriString)
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val pkgIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (pkgIntent.resolveActivity(context.packageManager) != null) {
                return runCatching { context.startActivity(pkgIntent) }
            }
        }
        val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (fallbackIntent.resolveActivity(context.packageManager) != null) {
            return runCatching { context.startActivity(fallbackIntent) }
        }
        return Result.failure(IllegalStateException("WhatsApp is not installed on this device."))
    }

    fun openDialerDraft(context: Context, phoneNumber: String): Result<Unit> {
        val sanitized = phoneNumber.trim().filter { it.isDigit() || it in setOf('+', '*', '#', '-', ' ') }.trim()
        if (sanitized.isBlank()) {
            return Result.failure(IllegalArgumentException("No valid phone number provided to dial."))
        }
        val dialIntent = Intent(
            Intent.ACTION_DIAL,
            Uri.parse("tel:${Uri.encode(sanitized)}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(dialIntent) }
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

    fun setAlarm(
        context: Context,
        hour: Int,
        minute: Int,
        message: String = "KHIZR Alarm"
    ): Result<Unit> {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val alarmIntent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, safeHour)
            putExtra(AlarmClock.EXTRA_MINUTES, safeMinute)
            putExtra(AlarmClock.EXTRA_MESSAGE, message.trim().ifBlank { "KHIZR Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(alarmIntent) }
    }

    fun setTimer(
        context: Context,
        seconds: Int,
        message: String = "KHIZR Timer"
    ): Result<Unit> {
        val safeSeconds = seconds.coerceIn(1, 86_400)
        val timerIntent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, message.trim().ifBlank { "KHIZR Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(timerIntent) }
    }

    fun openEmailDraft(
        context: Context,
        recipient: String = "",
        subject: String = "",
        body: String = ""
    ): Result<Unit> {
        val cleanRecipient = recipient.trim()
        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:${Uri.encode(cleanRecipient)}")
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject.trim())
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body.trim())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(emailIntent) }
    }

    fun openSmsDraft(
        context: Context,
        phoneNumber: String = "",
        message: String = ""
    ): Result<Unit> {
        val cleanPhone = phoneNumber.trim().filter { it.isDigit() || it in setOf('+', '*', '#', '-') }
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(cleanPhone)}")).apply {
            if (message.isNotBlank()) putExtra("sms_body", message.trim())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(smsIntent) }
    }

    fun openMusicSearch(context: Context, query: String): Result<Unit> {
        val clean = query.trim().ifBlank { "trending songs" }
        val encoded = URLEncoder.encode(clean, "UTF-8")

        val spotifyUriIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("spotify:search:$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (spotifyUriIntent.resolveActivity(context.packageManager) != null) {
            return runCatching { context.startActivity(spotifyUriIntent) }
        }

        val mediaSearchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(SearchManager.QUERY, clean)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (mediaSearchIntent.resolveActivity(context.packageManager) != null) {
            return runCatching { context.startActivity(mediaSearchIntent) }
        }

        val webSpotifyIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://open.spotify.com/search/$encoded")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(webSpotifyIntent) }
    }

    fun formatSystemHealthSummary(telemetry: DeviceTelemetryState): String {
        val batteryPart = if (telemetry.batteryPercent >= 0) {
            val chargeText = if (telemetry.isBatteryCharging) "Charging" else "On battery"
            val tempText = telemetry.batteryTempCelsius?.let { String.format(Locale.US, " (%.1f°C)", it) }.orEmpty()
            "Battery: ${telemetry.batteryPercent}% • $chargeText$tempText"
        } else {
            "Battery: Unavailable"
        }
        val storagePart = if (telemetry.totalStorageGb > 0.0) {
            String.format(
                Locale.US,
                "Storage: %.1f GB free of %.1f GB",
                telemetry.freeStorageGb,
                telemetry.totalStorageGb
            )
        } else {
            "Storage: Unavailable"
        }
        val networkPart = "Network: ${telemetry.networkStatusLabel}"
        return "$batteryPart\n$storagePart\n$networkPart"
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

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) {
            ((level.toFloat() / scale.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        } else {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
        }
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempC = if (rawTemp != null && rawTemp > Int.MIN_VALUE && rawTemp > 0) rawTemp / 10f else null

        val (freeGb, totalGb) = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val bytesPerGb = 1024.0 * 1024.0 * 1024.0
            val total = stat.totalBytes.toDouble() / bytesPerGb
            val free = stat.availableBytes.toDouble() / bytesPerGb
            free to total
        }.getOrDefault(0.0 to 0.0)

        val networkLabel = readNetworkLabel(context)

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
            batteryPercent = batteryPct,
            isBatteryCharging = isCharging,
            batteryTempCelsius = tempC,
            freeStorageGb = freeGb,
            totalStorageGb = totalGb,
            networkStatusLabel = networkLabel
        )
    }

    private fun readNetworkLabel(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "Unknown"
        val network = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return if (validated) "$transport (Online)" else "$transport (Limited)"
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
