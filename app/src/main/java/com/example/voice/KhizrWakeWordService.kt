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
 * "Hey KHIZR" hands-free trigger. Always shows a visible ongoing notification and never records silently.
 */
class KhizrWakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var keepListening = false
    private var isRestartScheduled = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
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
        _isServiceRunning.value = true
        _lastStatusNote.value = "Listening for \"Hey KHIZR\" (Foreground service active)"
        mainHandler.post { startRecognitionCycle() }
        return START_STICKY
    }

    private fun startRecognitionCycle() {
        if (!keepListening) return
        isRestartScheduled = false

        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }

        val sr = SpeechRecognizer.createSpeechRecognizer(applicationContext)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _lastStatusNote.value = "Waiting for \"Hey KHIZR\"…"
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (!keepListening) return
                val delayMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    error == SpeechRecognizer.ERROR_AUDIO
                ) {
                    1_200L
                } else {
                    450L
                }
                scheduleRestart(delayMs)
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val best = matches.firstOrNull().orEmpty().trim()
                if (best.isNotEmpty()) {
                    _lastHeardSnippet.value = best
                    val match = WakeWordMatcher.match(best)
                    if (match.triggered) {
                        _lastStatusNote.value = "Wake word detected: \"$best\""
                        _wakeEvents.tryEmit(
                            WakeWordTriggerEvent(
                                rawTranscript = best,
                                commandText = match.trailingCommand
                            )
                        )
                        // Pause briefly so active Voice Assistant or Listening screen can acquire mic cleanly
                        scheduleRestart(3_500L)
                        return
                    }
                }
                scheduleRestart(450L)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val best = matches.firstOrNull().orEmpty().trim()
                if (best.isNotEmpty()) {
                    _lastHeardSnippet.value = best
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 2)
        }
        try {
            sr.startListening(recIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Wake cycle startListening failed", e)
            scheduleRestart(1_200L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!keepListening || isRestartScheduled) return
        isRestartScheduled = true
        mainHandler.postDelayed({
            if (keepListening) {
                startRecognitionCycle()
            }
        }, delayMs)
    }

    private fun stopServiceCleanly() {
        keepListening = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
        _isServiceRunning.value = false
        _lastStatusNote.value = "Hey KHIZR wake listening stopped."
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        keepListening = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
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
    }
}
