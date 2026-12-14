package com.example.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import com.example.core.KhizrAssistantRuntime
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
 * User-controlled Android ForegroundService (`foregroundServiceType="microphone"`) for Always Active
 * "Hey KHIZR" wake-word standby:
 * - Never listens unless user explicitly opted in and granted RECORD_AUDIO
 * - Displays an ongoing notification showing live microphone/network/AI status with Pause/Resume & Stop controls
 * - Suspends recognition loops cleanly when paused or offline to conserve battery
 * - Dynamically monitors device unlock (ACTION_USER_PRESENT) while active
 * - Yields the microphone cleanly while active command capture or Algenib TTS runs
 */
class KhizrWakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val backoffController = WakeRecognizerBackoffController()

    private var recognizer: SpeechRecognizer? = null
    private var keepListening = false
    private var pausedByUser = false
    private var pausedForActiveCapture = false
    private var isNetworkOnline = true
    private var isRestartScheduled = false
    private var needsRecreateRecognizer = true
    private var cycleToken = 0L
    private var speechOnsetTimeNs = 0L
    private var partialWakeRunnable: Runnable? = null
    private var wakeTriggeredInCycle = false
    private var currentLocaleTag = "en-US"
    private var unlockReceiverRegistered = false

    private val userPresentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                runCatching {
                    KhizrAssistantRuntime.getInstance(applicationContext).onDeviceUnlockedEvent()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        ensureNotificationChannel()
        registerUnlockReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                runCatching {
                    KhizrAssistantRuntime.getInstance(applicationContext)
                        .stopAlwaysActiveCompletely(notifyService = false)
                }
                stopServiceCleanly()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                if (_isServiceRunning.value || keepListening) {
                    runCatching {
                        KhizrAssistantRuntime.getInstance(applicationContext)
                            .pauseAlwaysActive(notifyService = false)
                    }
                    pauseByUserInternal()
                    return START_STICKY
                }
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                if (keepListening && _isServiceRunning.value) {
                    runCatching {
                        KhizrAssistantRuntime.getInstance(applicationContext)
                            .resumeAlwaysActive(notifyService = false)
                    }
                    resumeByUserInternal()
                    return START_STICKY
                }
                // Service was evicted/recreated: fall through to foreground startup cleanly
            }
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

        KhizrBootUnlockReceiver.dismissStandbyNotification(this)

        val runtime = KhizrAssistantRuntime.getInstance(applicationContext)
        isNetworkOnline = runtime.networkMonitor.refreshNow().isOnline
        keepListening = true
        pausedByUser = false
        pausedForActiveCapture = false
        backoffController.recordSuccess()
        _isServiceRunning.value = true

        val reason = intent?.getStringExtra(EXTRA_START_REASON)
            ?: if (intent?.action == ACTION_RESUME) "user_resume" else "manual"
        runtime.onWakeServiceStarted(reason)
        refreshStatusAndNotification()
        mainHandler.post {
            if (isNetworkOnline && !pausedForActiveCapture && !pausedByUser) {
                startRecognitionCycle()
            }
        }
        return START_STICKY
    }

    internal fun pauseInternal() {
        mainHandler.post {
            if (!keepListening || pausedForActiveCapture) return@post
            pausedForActiveCapture = true
            clearScheduledWork()
            destroyWakeRecognizer()
            if (!pausedByUser) {
                _lastStatusNote.value = "Paused while KHIZR voice or TTS session is active"
                updateNotification()
            }
        }
    }

    internal fun resumeInternal() {
        mainHandler.post {
            if (!keepListening || pausedByUser) return@post
            pausedForActiveCapture = false
            refreshStatusAndNotification()
            if (isNetworkOnline) {
                scheduleRestart(240L)
            }
        }
    }

    internal fun pauseByUserInternal() {
        mainHandler.post {
            pausedByUser = true
            pausedForActiveCapture = false
            clearScheduledWork()
            destroyWakeRecognizer()
            _currentPhase.value = AlwaysActivePhase.PAUSED
            _lastStatusNote.value = "Paused by user (microphone off)"
            updateNotification()
        }
    }

    internal fun resumeByUserInternal() {
        mainHandler.post {
            if (!keepListening) return@post
            pausedByUser = false
            pausedForActiveCapture = false
            backoffController.recordSuccess()
            refreshStatusAndNotification()
            if (isNetworkOnline) {
                scheduleRestart(180L)
            }
        }
    }

    internal fun onConnectivityChangedInternal(online: Boolean) {
        mainHandler.post {
            val previous = isNetworkOnline
            isNetworkOnline = online
            if (!keepListening) return@post
            if (!online) {
                clearScheduledWork()
                destroyWakeRecognizer()
                if (!pausedByUser && !pausedForActiveCapture) {
                    _currentPhase.value = AlwaysActivePhase.WAITING_NETWORK
                    _lastStatusNote.value = "Offline — Microphone paused until internet returns"
                    updateNotification()
                }
            } else if (!previous || recognizer == null) {
                backoffController.recordSuccess()
                if (!pausedByUser && !pausedForActiveCapture) {
                    _currentPhase.value = AlwaysActivePhase.STANDBY_WAKE
                    _lastStatusNote.value = "Online • Listening for \"Hey KHIZR\"…"
                    updateNotification()
                    scheduleRestart(220L)
                }
            }
        }
    }

    internal fun updateLivePhaseInternal(phase: AlwaysActivePhase, note: String) {
        mainHandler.post {
            if (!keepListening) return@post
            _currentPhase.value = phase
            if (note.isNotBlank()) {
                _lastStatusNote.value = note
            }
            updateNotification()
        }
    }

    private fun refreshStatusAndNotification() {
        when {
            pausedByUser -> {
                _currentPhase.value = AlwaysActivePhase.PAUSED
                _lastStatusNote.value = "Paused by user (microphone off)"
            }
            !isNetworkOnline -> {
                _currentPhase.value = AlwaysActivePhase.WAITING_NETWORK
                _lastStatusNote.value = "Offline — Waiting for internet to reconnect…"
            }
            else -> {
                _currentPhase.value = AlwaysActivePhase.STANDBY_WAKE
                _lastStatusNote.value = "Online • Listening for \"Hey KHIZR\"…"
            }
        }
        updateNotification()
    }

    private fun startRecognitionCycle() {
        if (!keepListening || pausedForActiveCapture || pausedByUser || !isNetworkOnline) return
        isRestartScheduled = false
        wakeTriggeredInCycle = false
        clearPartialDebounce()
        speechOnsetTimeNs = 0L
        val currentToken = ++cycleToken

        val runtime = KhizrAssistantRuntime.getInstance(applicationContext)
        val desiredLocale = KhizrSpeechRecognizer.resolveLocaleTag(runtime.preferences.value.languageMode)
        if (desiredLocale != currentLocaleTag) {
            currentLocaleTag = desiredLocale
            needsRecreateRecognizer = true
        }

        if (needsRecreateRecognizer || recognizer == null) {
            destroyWakeRecognizer()
            recognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(applicationContext)
            }.getOrNull()
            needsRecreateRecognizer = false
        }

        val sr = recognizer ?: run {
            needsRecreateRecognizer = true
            val delayMs = backoffController.nextDelayMs(isNetworkOnline, hardError = true)
            if (delayMs != null) scheduleRestart(delayMs)
            return
        }

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (currentToken != cycleToken) return
                backoffController.recordSuccess()
                if (!pausedByUser && !pausedForActiveCapture) {
                    _currentPhase.value = AlwaysActivePhase.STANDBY_WAKE
                    _lastStatusNote.value = "Waiting for \"Hey KHIZR\" ($currentLocaleTag)…"
                }
            }

            override fun onBeginningOfSpeech() {
                if (currentToken != cycleToken) return
                speechOnsetTimeNs = System.nanoTime()
            }

            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if (currentToken != cycleToken || !keepListening || pausedForActiveCapture || pausedByUser) return
                clearPartialDebounce()
                if (wakeTriggeredInCycle) return

                // If Urdu pack isn't downloaded on device, transparently switch wake listener to en-US
                if ((error == 12 || error == 13) && currentLocaleTag != "en-US") {
                    currentLocaleTag = "en-US"
                    needsRecreateRecognizer = true
                    destroyWakeRecognizer()
                    scheduleRestart(250L)
                    return
                }

                val hardError = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    error == SpeechRecognizer.ERROR_AUDIO ||
                    error == SpeechRecognizer.ERROR_CLIENT ||
                    error == SpeechRecognizer.ERROR_NETWORK ||
                    error == SpeechRecognizer.ERROR_SERVER
                if (hardError) {
                    needsRecreateRecognizer = true
                    destroyWakeRecognizer()
                }
                val nextDelay = backoffController.nextDelayMs(isNetworkOnline, hardError = hardError)
                if (nextDelay != null) {
                    scheduleRestart(nextDelay)
                } else {
                    refreshStatusAndNotification()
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
                val nextDelay = backoffController.nextDelayMs(isNetworkOnline, hardError = false)
                if (nextDelay != null) {
                    scheduleRestart(nextDelay)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (currentToken != cycleToken || wakeTriggeredInCycle || pausedForActiveCapture || pausedByUser) return
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val best = matches.firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (best.isEmpty()) return

                _lastHeardSnippet.value = best
                val match = WakeWordMatcher.match(best)
                if (!match.triggered) return

                // Sliding silence window: if user keeps adding command words after "Hey KHIZR",
                // reset the timer on every partial so we wait until they finish speaking!
                clearPartialDebounce()
                val debounceMs = if (match.trailingCommand.isBlank()) 700L else 1_300L
                val snapshotBest = best
                val snapshotCommand = match.trailingCommand
                val runnable = Runnable {
                    if (currentToken == cycleToken &&
                        !wakeTriggeredInCycle &&
                        keepListening &&
                        !pausedForActiveCapture &&
                        !pausedByUser
                    ) {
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
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLocaleTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentLocaleTag)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 2)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 600L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_100L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 850L)
        }

        try {
            sr.startListening(recIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Wake cycle startListening failed", e)
            needsRecreateRecognizer = true
            destroyWakeRecognizer()
            val delayMs = backoffController.nextDelayMs(isNetworkOnline, hardError = true)
            if (delayMs != null) scheduleRestart(delayMs)
        }
    }

    private fun emitWakeTrigger(rawTranscript: String, trailingCommand: String) {
        if (wakeTriggeredInCycle || pausedByUser) return
        wakeTriggeredInCycle = true
        clearPartialDebounce()
        backoffController.recordSuccess()

        if (speechOnsetTimeNs > 0L) {
            val detectMs = ((System.nanoTime() - speechOnsetTimeNs) / 1_000_000L).coerceAtLeast(0L)
            KhizrLatencyTracker.record(LatencyStage.WAKE_WORD_DETECTION, detectMs)
        }

        // Release mic immediately so Phase 2 command recognizer acquires it cleanly with 0 conflict
        pausedForActiveCapture = true
        needsRecreateRecognizer = true
        destroyWakeRecognizer()

        _lastStatusNote.value = "Wake word detected: \"$rawTranscript\""
        updateNotification()
        _wakeEvents.tryEmit(
            WakeWordTriggerEvent(
                rawTranscript = rawTranscript,
                commandText = trailingCommand
            )
        )
        runCatching {
            KhizrAssistantRuntime.getInstance(applicationContext).onWakeWordTriggered(
                rawTranscript = rawTranscript,
                trailingCommand = trailingCommand
            )
        }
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
        if (!keepListening || pausedForActiveCapture || pausedByUser || !isNetworkOnline || isRestartScheduled) {
            return
        }
        isRestartScheduled = true
        mainHandler.postDelayed({
            isRestartScheduled = false
            if (keepListening && !pausedForActiveCapture && !pausedByUser && isNetworkOnline) {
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
        pausedByUser = false
        pausedForActiveCapture = false
        clearScheduledWork()
        destroyWakeRecognizer()
        _isServiceRunning.value = false
        _currentPhase.value = AlwaysActivePhase.STOPPED
        _lastStatusNote.value = "Hey KHIZR wake listening stopped."
        runCatching { KhizrAssistantRuntime.getInstance(applicationContext).onWakeServiceStopped() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        unregisterUnlockReceiver()
        keepListening = false
        pausedByUser = false
        pausedForActiveCapture = false
        clearScheduledWork()
        destroyWakeRecognizer()
        _isServiceRunning.value = false
        _currentPhase.value = AlwaysActivePhase.STOPPED
        super.onDestroy()
    }

    private fun registerUnlockReceiver() {
        if (unlockReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(userPresentReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(userPresentReceiver, filter)
            }
            unlockReceiverRegistered = true
        }.onFailure {
            Log.w(TAG, "Failed registering dynamic unlock receiver", it)
        }
    }

    private fun unregisterUnlockReceiver() {
        if (!unlockReceiverRegistered) return
        runCatching { unregisterReceiver(userPresentReceiver) }
        unlockReceiverRegistered = false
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

    private fun updateNotification() {
        if (!_isServiceRunning.value) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.notify(NOTIFICATION_ID, buildOngoingNotification()) }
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

        val toggleAction = Intent(this, KhizrWakeWordService::class.java).apply {
            action = if (pausedByUser) ACTION_RESUME else ACTION_PAUSE
        }
        val togglePauseActionIntent = if (pausedByUser && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                103,
                toggleAction,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else {
            PendingIntent.getService(
                this,
                103,
                toggleAction,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        val phase = _currentPhase.value
        val title = when {
            pausedByUser -> "KHIZR Paused • Mic Off"
            !isNetworkOnline -> "KHIZR Standby • Waiting for Internet"
            phase == AlwaysActivePhase.CAPTURING_COMMAND -> "KHIZR Listening • Speak Full Command"
            phase == AlwaysActivePhase.THINKING -> "KHIZR Thinking • Gemini Neural Core"
            phase == AlwaysActivePhase.AWAITING_CONFIRMATION -> "KHIZR Awaiting Your Confirmation"
            phase == AlwaysActivePhase.SPEAKING -> "KHIZR Speaking • Algenib Voice"
            else -> getString(R.string.wake_notification_title)
        }

        val body = when {
            pausedByUser -> "Microphone released. Tap Resume to listen for \"Hey KHIZR\" or Stop to disable."
            !isNetworkOnline -> "Network offline. Speech cycles paused to save battery; Gemini reconnects automatically."
            else -> _lastStatusNote.value.ifBlank { getString(R.string.wake_notification_body) }
        }

        val pauseOrResumeLabel = if (pausedByUser) {
            getString(R.string.wake_notification_resume)
        } else {
            getString(R.string.wake_notification_pause)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, pauseOrResumeLabel, togglePauseActionIntent)
            .addAction(0, getString(R.string.wake_notification_stop), stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "khizr_wake_word_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_STOP = "com.example.voice.ACTION_STOP_WAKE_WORD"
        const val ACTION_PAUSE = "com.example.voice.ACTION_PAUSE_WAKE_WORD"
        const val ACTION_RESUME = "com.example.voice.ACTION_RESUME_WAKE_WORD"
        const val ACTION_START_FROM_NOTIFICATION = "com.example.voice.ACTION_START_FROM_NOTIFICATION"
        const val EXTRA_START_REASON = "com.example.extra.START_REASON"

        @Volatile
        private var activeInstance: KhizrWakeWordService? = null

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _currentPhase = MutableStateFlow(AlwaysActivePhase.STOPPED)
        val currentPhase: StateFlow<AlwaysActivePhase> = _currentPhase.asStateFlow()

        private val _lastStatusNote = MutableStateFlow("Manual microphone mode active (Wake service off).")
        val lastStatusNote: StateFlow<String> = _lastStatusNote.asStateFlow()

        private val _lastHeardSnippet = MutableStateFlow("")
        val lastHeardSnippet: StateFlow<String> = _lastHeardSnippet.asStateFlow()

        private val _wakeEvents = MutableSharedFlow<WakeWordTriggerEvent>(extraBufferCapacity = 4)
        val wakeEvents: SharedFlow<WakeWordTriggerEvent> = _wakeEvents.asSharedFlow()

        fun start(context: Context, reason: String = "manual") {
            val intent = Intent(context, KhizrWakeWordService::class.java).apply {
                putExtra(EXTRA_START_REASON, reason)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startSafely(context: Context, reason: String = "auto"): Boolean {
            return try {
                start(context, reason)
                true
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start foreground wake service ($reason): ${e.localizedMessage}")
                false
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, KhizrWakeWordService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
                .onFailure { context.stopService(Intent(context, KhizrWakeWordService::class.java)) }
        }

        fun pauseByUser(context: Context) {
            activeInstance?.pauseByUserInternal()
            if (!_isServiceRunning.value) return
            val intent = Intent(context, KhizrWakeWordService::class.java).apply {
                action = ACTION_PAUSE
            }
            runCatching { context.startService(intent) }
        }

        fun resumeByUser(context: Context, isOnline: Boolean) {
            val instance = activeInstance
            if (instance != null && instance.keepListening) {
                instance.isNetworkOnline = isOnline
                instance.resumeByUserInternal()
            } else {
                startSafely(context, reason = "user_resume")
            }
        }

        fun onConnectivityChanged(isOnline: Boolean) {
            activeInstance?.onConnectivityChangedInternal(isOnline)
        }

        fun onDeviceUnlocked() {
            activeInstance?.let { instance ->
                instance.mainHandler.post {
                    instance.refreshStatusAndNotification()
                    if (instance.keepListening &&
                        !instance.pausedByUser &&
                        !instance.pausedForActiveCapture &&
                        instance.isNetworkOnline &&
                        instance.recognizer == null
                    ) {
                        instance.scheduleRestart(200L)
                    }
                }
            }
        }

        fun updateLivePhase(phase: AlwaysActivePhase, note: String = "") {
            activeInstance?.updateLivePhaseInternal(phase, note)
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
