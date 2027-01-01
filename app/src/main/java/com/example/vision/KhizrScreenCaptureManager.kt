package com.example.vision

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

data class ScreenUnderstandingUiState(
    val isSessionActive: Boolean = false,
    val isCapturingFrame: Boolean = false,
    val lastCapturedAtMillis: Long? = null,
    val statusNote: String = "Screen sharing is off. Opt in to let KHIZR inspect the current screen.",
    val lastError: String? = null
)

/**
 * Pure-Kotlin helpers & session manager for opt-in MediaProjection Live Screen Understanding.
 * Never starts automatically, never records video, and captures a single frame strictly on user request.
 */
object KhizrScreenCaptureManager {

    private val _state = MutableStateFlow(ScreenUnderstandingUiState())
    val state: StateFlow<ScreenUnderstandingUiState> = _state.asStateFlow()

    @Volatile
    private var mediaProjection: MediaProjection? = null

    @Volatile
    private var imageReader: ImageReader? = null

    @Volatile
    private var virtualDisplay: VirtualDisplay? = null

    @Volatile
    private var captureWidth: Int = 720

    @Volatile
    private var captureHeight: Int = 1280

    @Volatile
    internal var pendingResultCode: Int = Activity.RESULT_CANCELED

    @Volatile
    internal var pendingResultIntent: Intent? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    fun createConsentIntent(context: Context): Intent {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        return mpm.createScreenCaptureIntent()
    }

    fun startWithConsentResult(context: Context, resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK || data == null) {
            _state.value = ScreenUnderstandingUiState(
                isSessionActive = false,
                statusNote = "Screen sharing consent was cancelled.",
                lastError = null
            )
            return
        }
        pendingResultCode = resultCode
        pendingResultIntent = data
        KhizrScreenCaptureService.start(context)
    }

    internal fun attachProjectionFromService(serviceContext: Context): Boolean {
        val data = pendingResultIntent ?: return false
        val code = pendingResultCode
        pendingResultIntent = null
        pendingResultCode = Activity.RESULT_CANCELED

        val mpm = serviceContext.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return false
        val projection = runCatching { mpm.getMediaProjection(code, data) }.getOrNull() ?: return false

        val (width, height, density) = computeCaptureGeometry(serviceContext)
        captureWidth = width
        captureHeight = height

        tearDownProjectionResources()
        mediaProjection = projection
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                super.onStop()
                tearDownProjectionResources()
                _state.value = ScreenUnderstandingUiState(
                    isSessionActive = false,
                    statusNote = "Screen sharing ended."
                )
                KhizrScreenCaptureService.stop(serviceContext)
            }
        }, mainHandler)

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        virtualDisplay = projection.createVirtualDisplay(
            "khizr-live-screen",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler
        )

        _state.value = ScreenUnderstandingUiState(
            isSessionActive = true,
            statusNote = "Screen sharing active (${width}x$height). Ask KHIZR about your screen anytime."
        )
        return true
    }

    fun stopSession(context: Context? = null) {
        tearDownProjectionResources()
        _state.value = ScreenUnderstandingUiState(
            isSessionActive = false,
            statusNote = "Screen sharing stopped."
        )
        if (context != null) {
            KhizrScreenCaptureService.stop(context)
        }
    }

    fun reportError(message: String) {
        _state.value = _state.value.copy(
            isCapturingFrame = false,
            lastError = message
        )
    }

    suspend fun captureSingleFrame(): Result<Bitmap> {
        val reader = imageReader
        if (!_state.value.isSessionActive || mediaProjection == null || reader == null) {
            return Result.failure(
                IllegalStateException("Screen sharing is not active. Tap 'Share Screen' first.")
            )
        }

        _state.value = _state.value.copy(isCapturingFrame = true, lastError = null)
        return try {
            withContext(Dispatchers.Default) {
                var captured: Bitmap? = null
                repeat(8) { attempt ->
                    val image = runCatching { reader.acquireLatestImage() }.getOrNull()
                    if (image != null) {
                        try {
                            val plane = image.planes.firstOrNull()
                            val buffer: ByteBuffer? = plane?.buffer
                            if (plane != null && buffer != null) {
                                val pixelStride = plane.pixelStride
                                val rowStride = plane.rowStride
                                val rowPadding = rowStride - pixelStride * image.width
                                val rawBitmap = Bitmap.createBitmap(
                                    image.width + rowPadding / pixelStride,
                                    image.height,
                                    Bitmap.Config.ARGB_8888
                                )
                                rawBitmap.copyPixelsFromBuffer(buffer)
                                val cropped = if (rawBitmap.width > image.width) {
                                    Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height).also {
                                        rawBitmap.recycle()
                                    }
                                } else {
                                    rawBitmap
                                }
                                captured = downscaleBitmapIfNeeded(cropped, maxDim = 1024)
                            }
                        } finally {
                            image.close()
                        }
                    }
                    if (captured != null) return@repeat
                    if (attempt < 7) delay(75L)
                }

                val finalBmp = captured
                if (finalBmp != null) {
                    _state.value = _state.value.copy(
                        isCapturingFrame = false,
                        lastCapturedAtMillis = System.currentTimeMillis(),
                        statusNote = "Captured live screen frame for Gemini inspection.",
                        lastError = null
                    )
                    Result.success(finalBmp)
                } else {
                    _state.value = _state.value.copy(
                        isCapturingFrame = false,
                        lastError = "No live screen frame was ready yet. Try scrolling or asking again."
                    )
                    Result.failure(IllegalStateException("Unable to read a live frame from the screen buffer."))
                }
            }
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                isCapturingFrame = false,
                lastError = e.localizedMessage ?: "Screen frame capture failed."
            )
            Result.failure(e)
        }
    }

    internal fun buildScreenQuestionPrompt(rawQuestion: String): String {
        val clean = rawQuestion.trim()
        val isGenericExplain = clean.isBlank() ||
            clean.contains("samjho", ignoreCase = true) ||
            clean.contains("understand my screen", ignoreCase = true) ||
            clean.contains("explain this screen", ignoreCase = true) ||
            clean.contains("explain screen", ignoreCase = true) ||
            clean.contains("is screen par kya", ignoreCase = true) ||
            clean.contains("kya likha hai", ignoreCase = true) ||
            clean.contains("share screen", ignoreCase = true) ||
            clean.contains("اسکرین")
        return if (isGenericExplain) {
            "Look carefully at this live Android screen capture. Explain concisely in plain spoken language (no markdown) what is visible on screen, read key visible text or UI controls, highlight any errors or warnings, and suggest the best next step."
        } else {
            "Live Android screen understanding request from the user: \"$clean\". Read any visible UI text, labels, error codes, forms, or instructions in this screenshot and answer accurately and concisely in plain spoken language."
        }
    }

    internal fun buildImageQuestionPrompt(rawQuestion: String, sourceLabel: String = "photo"): String {
        val clean = rawQuestion.trim()
        return if (clean.isBlank()) {
            "Inspect this $sourceLabel carefully. Identify visible objects, extract any readable text accurately, flag any warnings or errors, and explain clearly what the user is looking at."
        } else {
            "Image understanding request ($sourceLabel): \"$clean\". Carefully inspect the image, read any visible text or labels, and answer concisely and accurately."
        }
    }

    internal fun downscaleBitmapIfNeeded(source: Bitmap, maxDim: Int = 1024): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true).also {
            if (it !== source) source.recycle()
        }
    }

    private fun computeCaptureGeometry(context: Context): Triple<Int, Int, Int> {
        val dm = DisplayMetrics()
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            val density = context.resources.displayMetrics.densityDpi.coerceAtLeast(160)
            val w = (bounds.width().coerceAtLeast(720) / 2).coerceIn(480, 960)
            val h = (bounds.height().coerceAtLeast(1080) / 2).coerceIn(720, 1920)
            return Triple(w, h, density)
        }
        @Suppress("DEPRECATION")
        wm?.defaultDisplay?.getRealMetrics(dm)
        val rawW = if (dm.widthPixels > 0) dm.widthPixels else 1080
        val rawH = if (dm.heightPixels > 0) dm.heightPixels else 1920
        val density = if (dm.densityDpi > 0) dm.densityDpi else 320
        return Triple((rawW / 2).coerceIn(480, 960), (rawH / 2).coerceIn(720, 1920), density)
    }

    private fun tearDownProjectionResources() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }
}
