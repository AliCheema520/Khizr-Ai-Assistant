package com.example.live

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * Pure-Kotlin + in-memory Bitmap diffing, compression, adaptive quality, and change-detection
 * engine for Live Screen Streaming. Never persists raw screenshots to disk.
 */
object KhizrLiveScreenStreamEngine {

    private const val SIGNATURE_GRID = 16
    private const val CHANGE_THRESHOLD_RATIO = 0.045f
    private const val MAX_SESSION_MS_DEFAULT = 15L * 60L * 1000L

    private val _stats = MutableStateFlow(LiveStreamStats())
    val stats: StateFlow<LiveStreamStats> = _stats.asStateFlow()

    @Volatile
    private var previousSignature: IntArray? = null

    @Volatile
    private var lastClickKey: String? = null

    @Volatile
    private var lastClickTimestampMs: Long = 0L

    @Volatile
    var isPaused: Boolean = false
        private set

    fun startSession(nowMillis: Long = System.currentTimeMillis()) {
        previousSignature = null
        isPaused = false
        _stats.value = LiveStreamStats(
            sessionStartedMillis = nowMillis,
            lastUpdatedMillis = nowMillis
        )
    }

    fun pause() {
        isPaused = true
    }

    fun resume() {
        isPaused = false
    }

    fun stopSession() {
        previousSignature = null
        isPaused = false
        lastClickKey = null
        lastClickTimestampMs = 0L
        _stats.value = LiveStreamStats()
    }

    fun isSessionTimedOut(
        nowMillis: Long = System.currentTimeMillis(),
        maxDurationMs: Long = MAX_SESSION_MS_DEFAULT
    ): Boolean {
        val start = _stats.value.sessionStartedMillis ?: return false
        return (nowMillis - start) >= maxDurationMs
    }

    fun adaptQualityForNetwork(isOnline: Boolean, isMetered: Boolean): LiveFrameQuality = when {
        !isOnline -> LiveFrameQuality.ECO
        isMetered -> LiveFrameQuality.ECO
        else -> LiveFrameQuality.BALANCED
    }

    /**
     * Computes a compact 16x16 luma grid signature purely in memory for fast change detection.
     */
    fun computeLumaSignature(bitmap: Bitmap): IntArray {
        val small = Bitmap.createScaledBitmap(bitmap, SIGNATURE_GRID, SIGNATURE_GRID, true)
        val pixels = IntArray(SIGNATURE_GRID * SIGNATURE_GRID)
        small.getPixels(pixels, 0, SIGNATURE_GRID, 0, 0, SIGNATURE_GRID, SIGNATURE_GRID)
        if (small !== bitmap) {
            runCatching { small.recycle() }
        }
        return IntArray(pixels.size) { idx ->
            val p = pixels[idx]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            (r * 30 + g * 59 + b * 11) / 100
        }
    }

    /**
     * Returns normalized mean absolute difference in [0f..1f].
     */
    fun computeSignatureDelta(a: IntArray?, b: IntArray): Float {
        if (a == null || a.size != b.size || b.isEmpty()) return 1f
        var sumDiff = 0L
        for (i in b.indices) {
            sumDiff += abs(a[i] - b[i])
        }
        return (sumDiff.toFloat() / (b.size * 255f)).coerceIn(0f, 1f)
    }

    /**
     * Evaluates a captured frame: checks pause, detects visual change or package change,
     * compresses to JPEG in memory only when changed (or when [forceSend] is true).
     */
    fun evaluateFrame(
        bitmap: Bitmap,
        activePackage: String,
        quality: LiveFrameQuality,
        forceSend: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): EvaluatedFrameResult {
        if (isPaused) {
            return EvaluatedFrameResult(
                shouldAnalyze = false,
                changedFromPrevious = false,
                deltaRatio = 0f,
                jpegBytes = null,
                packageChanged = false
            )
        }

        val currentSig = computeLumaSignature(bitmap)
        val delta = computeSignatureDelta(previousSignature, currentSig)
        val curStats = _stats.value
        val packageChanged = activePackage.isNotBlank() &&
            curStats.lastActivePackage.isNotBlank() &&
            !activePackage.equals(curStats.lastActivePackage, ignoreCase = true)

        val changed = previousSignature == null || delta >= CHANGE_THRESHOLD_RATIO || packageChanged
        val shouldAnalyze = forceSend || changed

        val jpegBytes = if (shouldAnalyze) {
            previousSignature = currentSig
            compressInMemory(bitmap, quality)
        } else {
            null
        }

        _stats.value = curStats.copy(
            framesSampled = curStats.framesSampled + 1,
            framesChanged = curStats.framesChanged + if (changed) 1 else 0,
            framesDroppedSame = curStats.framesDroppedSame + if (!shouldAnalyze) 1 else 0,
            lastFrameBytes = jpegBytes?.size ?: curStats.lastFrameBytes,
            lastFrameDeltaRatio = delta,
            lastActivePackage = activePackage.ifBlank { curStats.lastActivePackage },
            lastUpdatedMillis = nowMillis
        )

        return EvaluatedFrameResult(
            shouldAnalyze = shouldAnalyze,
            changedFromPrevious = changed,
            deltaRatio = delta,
            jpegBytes = jpegBytes,
            packageChanged = packageChanged
        )
    }

    fun compressInMemory(bitmap: Bitmap, quality: LiveFrameQuality): ByteArray {
        val scaled = scaleIfNeeded(bitmap, quality.maxDimensionPx)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, out)
        if (scaled !== bitmap) {
            runCatching { scaled.recycle() }
        }
        return out.toByteArray()
    }

    private fun scaleIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val factor = maxDim.toFloat() / maxOf(w, h).toFloat()
        val tw = (w * factor).toInt().coerceAtLeast(1)
        val th = (h * factor).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, tw, th, true)
    }

    /** Prevents duplicate rapid agent clicks on the exact same normalized target. */
    fun shouldAllowActionClick(
        actionKey: String,
        cooldownMs: Long = 1_200L,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val prevKey = lastClickKey
        val elapsed = nowMillis - lastClickTimestampMs
        if (prevKey != null && prevKey == actionKey && elapsed in 0 until cooldownMs) {
            return false
        }
        lastClickKey = actionKey
        lastClickTimestampMs = nowMillis
        return true
    }

    fun resetForTest() {
        stopSession()
    }
}

data class EvaluatedFrameResult(
    val shouldAnalyze: Boolean,
    val changedFromPrevious: Boolean,
    val deltaRatio: Float,
    val jpegBytes: ByteArray?,
    val packageChanged: Boolean
)
