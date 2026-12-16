package com.example.intelligence

import android.content.Context
import com.example.smart.AppMatchResolution
import com.example.smart.DeviceTelemetryState
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrAppCommandEngine
import com.example.smart.KhizrSmartActionsHelper

/**
 * Phase 2 — Android Control Engine:
 * Executes supported Android actions strictly through official APIs, PackageManager <queries>,
 * and user-authorized permissions while recording every control action in [SecurityEngine].
 */
class AndroidControlEngine(
    context: Context,
    private val securityEngine: SecurityEngine
) {
    private val appContext = context.applicationContext

    fun queryInstalledApps(includeIcons: Boolean = true): List<InstalledAppInfo> {
        return KhizrSmartActionsHelper.queryLaunchableApps(appContext, includeIcons = includeIcons)
    }

    fun resolveApp(query: String, installedApps: List<InstalledAppInfo>): AppMatchResolution {
        return KhizrAppCommandEngine.resolveAppMatch(query, installedApps)
    }

    fun launchApp(app: InstalledAppInfo): Result<Unit> {
        val result = KhizrSmartActionsHelper.launchApp(appContext, app.packageName)
        securityEngine.recordAction(
            category = "ANDROID_CONTROL",
            actionName = "LAUNCH_APP",
            outcome = if (result.isSuccess) SecurityActionOutcome.EXECUTED else SecurityActionOutcome.FAILED,
            detail = if (result.isSuccess) {
                "Launched ${app.label} (${app.packageName})"
            } else {
                "Failed to launch ${app.label}: ${result.exceptionOrNull()?.localizedMessage ?: "error"}"
            }
        )
        return result
    }

    fun readTelemetry(): DeviceTelemetryState {
        return KhizrSmartActionsHelper.readDeviceTelemetry(appContext)
    }

    fun setMediaVolumePercent(percent: Int): DeviceTelemetryState {
        val state = KhizrSmartActionsHelper.setMediaVolumePercent(appContext, percent)
        securityEngine.recordAction(
            category = "ANDROID_CONTROL",
            actionName = "SET_MEDIA_VOLUME",
            outcome = SecurityActionOutcome.EXECUTED,
            detail = "Media volume set to ${state.mediaVolumePercent}%"
        )
        return state
    }

    fun setBrightnessPercent(percent: Int): Result<DeviceTelemetryState> {
        val res = KhizrSmartActionsHelper.setSystemBrightnessPercent(appContext, percent)
        securityEngine.recordAction(
            category = "ANDROID_CONTROL",
            actionName = "SET_BRIGHTNESS",
            outcome = if (res.isSuccess) SecurityActionOutcome.EXECUTED else SecurityActionOutcome.BLOCKED_PERMISSION,
            detail = res.fold(
                onSuccess = { "Brightness set to ${it.brightnessPercent}%" },
                onFailure = { it.localizedMessage ?: "WRITE_SETTINGS not granted" }
            )
        )
        return res
    }

    fun setDoNotDisturb(enable: Boolean): Result<DeviceTelemetryState> {
        val res = KhizrSmartActionsHelper.setDoNotDisturbEnabled(appContext, enable)
        securityEngine.recordAction(
            category = "ANDROID_CONTROL",
            actionName = "SET_DND",
            outcome = if (res.isSuccess) SecurityActionOutcome.EXECUTED else SecurityActionOutcome.BLOCKED_PERMISSION,
            detail = res.fold(
                onSuccess = { if (enable) "DND enabled" else "DND disabled" },
                onFailure = { it.localizedMessage ?: "DND policy access not granted" }
            )
        )
        return res
    }

    fun setFlashlight(enable: Boolean): Result<Boolean> {
        val res = KhizrSmartActionsHelper.setTorchEnabled(appContext, enable)
        securityEngine.recordAction(
            category = "ANDROID_CONTROL",
            actionName = "SET_TORCH",
            outcome = if (res.isSuccess) SecurityActionOutcome.EXECUTED else SecurityActionOutcome.FAILED,
            detail = res.fold(
                onSuccess = { state -> if (state) "Flashlight ON" else "Flashlight OFF" },
                onFailure = { it.localizedMessage ?: "Torch unavailable" }
            )
        )
        return res
    }
}
