package com.example.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.KhizrLatencyTracker
import com.example.core.LatencyStage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "KhizrWakeWordService"

data class WakeWordTriggerEvent(
    val rawTranscript: String,
    val commandText: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * User-controlled Android ForegroundService (`foregroundServiceType="microphone"`) for optional
 * "Hey KHIZR" hands-free trigger.
 * - Reuses a single SpeechRecognizer across idle cycles to avoid binder setup lag
 * - Supports fast partial-result wake triggering with a short trailing-command debounce
 * - Yields the microphone cleanly via pauseForActiveCapture / resumeAfterActiveCapture so manual
 *   voice input and TTS playback never collide with wake-word listening
 * - Always displays a visible ongoing microphone notification with one-tap Stop control
 */
class KhizrWakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var keepListening = false
    private var pausedForActiveCapture = false
    private var isRestartScheduled = false
    private var needsRecreateRecognizer = true
    private var cycleToken = 0L
    private var speechOnsetTimeNs = 0L
    private var partialWakeRunnable: Runnable? = null
    private var wakeTriggeredInCycle = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServiceCleanly()
            return START_NOT_STICKY
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic || !SpeechRecognizer.isRecognitionAvailable(this)) {
            _lastStatusNote.value = if (!hasMic) {
                "Microphone permission is required to enable Hey KHIZR."
            } else {
                "Android SpeechRecognizer is unavailable on this device."
            }
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildOngoingNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enter foreground microphone service", e)
            _lastStatusNote.value = e.localizedMessage ?: "Unable to start foreground wake service."
            stopSelf()
            return START_NOT_STICKY
        }

        keepListening = true
        pausedForActiveCapture = false
        _isServiceRunning.value = true
        _lastStatusNote.value = "Listening for \"Hey KHIZR\" (Foreground service active)"
        mainHandler.post { startRecognitionCycle() }
        return START_STICKY
    }

    internal fun pauseInternal() {
        mainHandler.post {
            if (!keepListening || pausedForActiveCapture) return@post
            pausedForActiveCapture = true
            clearScheduledWork()
            destroyWakeRecognizer()
            _lastStatusNote.value = "Paused while KHIZR voice session is active"
        }
    }

    internal fun resumeInternal() {
        mainHandler.post {
            if (!keepListening || !pausedForActiveCapture) return@post
            pausedForActiveCapture = false
            _lastStatusNote.value = "Waiting for \"Hey KHIZR\"…"
            scheduleRestart(220L)
        }
    }

    private fun startRecognitionCycle() {
        if (!keepListening || pausedForActiveCapture) return
        isRestartScheduled = false
        wakeTriggeredInCycle = false
        clearPartialDebounce()
        speechOnsetTimeNs = 0L
        val currentToken = ++cycleToken

        if (needsRecreateRecognizer || recognizer == null) {
            destroyWakeRecognizer()
            recognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(applicationContext)
            }.getOrNull()
            needsRecreateRecognizer = false
        }

        val sr = recognizer ?: run {
            needsRecreateRecognizer = true
            scheduleRestart(700L)
            return
        }

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (currentToken != cycleToken) return
                _lastStatusNote.value = "Waiting for \"Hey KHIZR\"…"
            }

            override fun onBeginningOfSpeech() {
                if (currentToken != cycleToken) return
                speechOnsetTimeNs = System.nanoTime()
            }

            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if (currentToken != cycleToken || !keepListening || pausedForActiveCapture) return
                clearPartialDebounce()
                if (wakeTriggeredInCycle) return

                val hardError = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    error == SpeechRecognizer.ERROR_AUDIO ||
                    error == SpeechRecognizer.ERROR_CLIENT
                if (hardError) {
                    needsRecreateRecognizer = true
                    destroyWakeRecognizer()
                    scheduleRestart(700L)
                } else {
                    scheduleRestart(120L)
                }
            }

            override fun onResults(results: Bundle?) {
                if (currentToken != cycleToken || wakeTriggeredInCycle) return
                clearPartialDebounce()

                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val best = matches.firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (best.isNotEmpty()) {
                    _lastHeardSnippet.value = best
                    val match = WakeWordMatcher.match(best)
                    if (match.triggered) {
                        emitWakeTrigger(best, match.trailingCommand)
                        return
                    }
                }
                scheduleRestart(120L)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (currentToken != cycleToken || wakeTriggeredInCycle || pausedForActiveCapture) return
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val best = matches.firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (best.isEmpty()) return

                _lastHeardSnippet.value = best
                val match = WakeWordMatcher.match(best)
                if (!match.triggered) return

                clearPartialDebounce()
                // Shorter debounce when user just spoke "Hey KHIZR"; longer window if trailing command is still arriving
                val debounceMs = if (match.trailingCommand.isBlank()) 320L else 900L
                val snapshotBest = best
                val snapshotCommand = match.trailingCommand
                val runnable = Runnable {
                    if (currentToken == cycleToken && !wakeTriggeredInCycle && keepListening && !pausedForActiveCapture) {
                        emitWakeTrigger(snapshotBest, snapshotCommand)
                    }
                }
                partialWakeRunnable = runnable
                mainHandler.postDelayed(runnable, debounceMs)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 2)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
        }

        try {
            sr.startListening(recIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Wake cycle startListening failed", e)
            needsRecreateRecognizer = true
            destroyWakeRecognizer()
            scheduleRestart(700L)
        }
    }

    private fun emitWakeTrigger(rawTranscript: String, trailingCommand: String) {
        if (wakeTriggeredInCycle) return
        wakeTriggeredInCycle = true
        clearPartialDebounce()

        if (speechOnsetTimeNs > 0L) {
            val detectMs = ((System.nanoTime() - speechOnsetTimeNs) / 1_000_000L).coerceAtLeast(0L)
            KhizrLatencyTracker.record(LatencyStage.WAKE_WORD_DETECTION, detectMs)
        }

        // Release mic immediately so active Voice Assistant / Listening screen acquires it cleanly with 0 conflict
        pausedForActiveCapture = true
        needsRecreateRecognizer = true
        destroyWakeRecognizer()

        _lastStatusNote.value = "Wake word detected: \"$rawTranscript\""
        _wakeEvents.tryEmit(
            WakeWordTriggerEvent(
                rawTranscript = rawTranscript,
                commandText = trailingCommand
            )
        )
    }

    private fun clearPartialDebounce() {
        partialWakeRunnable?.let { mainHandler.removeCallbacks(it) }
        partialWakeRunnable = null
    }

    private fun clearScheduledWork() {
        clearPartialDebounce()
        mainHandler.removeCallbacksAndMessages(null)
        isRestartScheduled = false
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!keepListening || pausedForActiveCapture || isRestartScheduled) return
        isRestartScheduled = true
        mainHandler.postDelayed({
            isRestartScheduled = false
            if (keepListening && !pausedForActiveCapture) {
                startRecognitionCycle()
            }
        }, delayMs)
    }

    private fun destroyWakeRecognizer() {
        val current = recognizer ?: return
        recognizer = null
        runCatching { current.cancel() }
        runCatching { current.destroy() }
    }

    private fun stopServiceCleanly() {
        keepListening = false
        pausedForActiveCapture = false
        clearScheduledWork()
        destroyWakeRecognizer()
        _isServiceRunning.value = false
        _lastStatusNote.value = "Hey KHIZR wake listening stopped."
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        keepListening = false
        pausedForActiveCapture = false
        clearScheduledWork()
        destroyWakeRecognizer()
        _isServiceRunning.value = false
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.wake_notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildOngoingNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, KhizrWakeWordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.wake_notification_title))
            .setContentText(getString(R.string.wake_notification_body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.wake_notification_stop), stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "khizr_wake_word_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_STOP = "com.example.voice.ACTION_STOP_WAKE_WORD"

        @Volatile
        private var activeInstance: KhizrWakeWordService? = null

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _lastStatusNote = MutableStateFlow("Manual microphone mode active (Wake service off).")
        val lastStatusNote: StateFlow<String> = _lastStatusNote.asStateFlow()

        private val _lastHeardSnippet = MutableStateFlow("")
        val lastHeardSnippet: StateFlow<String> = _lastHeardSnippet.asStateFlow()

        private val _wakeEvents = MutableSharedFlow<WakeWordTriggerEvent>(extraBufferCapacity = 4)
        val wakeEvents: SharedFlow<WakeWordTriggerEvent> = _wakeEvents.asSharedFlow()

        fun start(context: Context) {
            val intent = Intent(context, KhizrWakeWordService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, KhizrWakeWordService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
                .onFailure { context.stopService(Intent(context, KhizrWakeWordService::class.java)) }
        }

        /** Temporarily yields the microphone while active foreground voice/TTS runs. */
        fun pauseForActiveCapture() {
            activeInstance?.pauseInternal()
        }

        /** Resumes wake-word monitoring after active foreground voice/TTS finishes. */
        fun resumeAfterActiveCapture() {
            activeInstance?.resumeInternal()
        }
    }
}
