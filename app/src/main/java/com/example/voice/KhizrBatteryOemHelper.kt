package com.example.voice

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import java.util.Locale

data class BatteryOemReadinessState(
    val isIgnoringBatteryOptimizations: Boolean = false,
    val isPowerSaveMode: Boolean = false,
    val manufacturerLabel: String = "Android",
    val oemGuidance: String = ""
)

/**
 * Play-safe Battery Optimization & OEM Background Readiness inspector for Always Ready Mode.
 * Uses only read-only PowerManager queries and official Settings intents (zero restricted
 * `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` manifest permission).
 */
object KhizrBatteryOemHelper {

    fun oemBackgroundGuidance(manufacturerRaw: String): String {
        val mfg = manufacturerRaw.trim().lowercase(Locale.ROOT)
        return when {
            mfg.contains("xiaomi") || mfg.contains("redmi") || mfg.contains("poco") ->
                "Xiaomi / HyperOS / MIUI: Set KHIZR Battery Saver to 'No restrictions' and enable 'Autostart' in App Info if standby pauses."
            mfg.contains("samsung") ->
                "Samsung OneUI: Exclude KHIZR from 'Sleeping apps' / 'Deep sleeping apps' and set Battery to 'Unrestricted' for reliable Always Ready standby."
            mfg.contains("oppo") || mfg.contains("realme") || mfg.contains("oneplus") ->
                "ColorOS / OxygenOS: Enable 'Allow background activity' and 'Allow auto launch' in Battery Usage settings if service stops."
            mfg.contains("vivo") || mfg.contains("iqoo") ->
                "Funtouch / OriginOS: Set Background power consumption to 'High background power usage' in Battery settings."
            mfg.contains("huawei") || mfg.contains("honor") ->
                "EMUI / MagicOS: Switch App Launch from 'Manage automatically' to Manual and allow 'Run in background'."
            else ->
                "Android Stock / Pixel: Choose 'Unrestricted' under App Battery Usage if Adaptive Battery suspends standby listening."
        }
    }

    fun readStatus(context: Context): BatteryOemReadinessState {
        val pm = context.getSystemService(PowerManager::class.java)
        val ignoring = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        val powerSave = pm?.isPowerSaveMode ?: false
        val mfg = Build.MANUFACTURER?.trim().orEmpty().ifBlank { "Android" }
        return BatteryOemReadinessState(
            isIgnoringBatteryOptimizations = ignoring,
            isPowerSaveMode = powerSave,
            manufacturerLabel = mfg.replaceFirstChar { it.uppercase(Locale.ROOT) },
            oemGuidance = oemBackgroundGuidance(mfg)
        )
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val detailsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            if (batteryIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(batteryIntent)
            } else {
                context.startActivity(detailsIntent)
            }
        }.onFailure {
            runCatching { context.startActivity(detailsIntent) }
        }
    }
}
