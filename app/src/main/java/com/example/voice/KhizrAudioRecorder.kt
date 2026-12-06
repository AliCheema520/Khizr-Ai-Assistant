package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.example.core.KhizrLatencyTracker
import com.example.core.LatencyStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val TAG = "KhizrAudioRecorder"

data class AudioCaptureResult(
    val wavBytes: ByteArray,
    val durationMs: Long,
    val peakRms: Float,
    val avgRms: Float,
    val peakDbfs: Int,
    val micSignalDetected: Boolean
)

/**
 * Direct Android AudioRecord capture engine for KHIZR's Gemini Audio Transcription mode.
 * - Thread-safe AudioRecord lifecycle with duplicate-session prevention
 * - Tracks microphone signal energy (RMS / dBFS) strictly as audio-level telemetry,
 *   never treating raw mic volume as successful speech recognition
 * - Adaptive noise-floor tracking so background hiss does not trigger false auto-stops
 * - Gentle peak gain normalization for quiet microphones before RIFF/WAV encoding
 */
class KhizrAudioRecorder {

    companion object {
        private const val SAMPLE_RATE_HZ = 16_000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val MAX_RECORDING_MS = 25_000L
        private const val CALIBRATION_WINDOW_MS = 300L
        private const val BASE_SIGNAL_RMS_THRESHOLD = 0.008f
        private const val CONSECUTIVE_ACTIVE_FRAMES_REQUIRED = 2
        private const val MIN_ACTIVE_SIGNAL_BEFORE_AUTO_STOP_MS = 750L
        private const val SILENCE_AUTO_STOP_MS = 1_300L
        private const val MIN_PCM_BYTES = 6_400 // 200ms at 16kHz 16-bit mono
    }

    private val recorderLock = Any()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _micSignalActive = MutableStateFlow(false)
    val micSignalActive: StateFlow<Boolean> = _micSignalActive.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    @Volatile
    private var stopRequested: Boolean = false

    @Volatile
    private var cancelRequested: Boolean = false

    private var activeRecorder: AudioRecord? = null
    private var recordingJob: Job? = null

    @SuppressLint("MissingPermission")
    fun startRecording(
        scope: CoroutineScope,
        onComplete: (AudioCaptureResult) -> Unit,
        onError: (String) -> Unit
    ) {
        synchronized(recorderLock) {
            if (_isRecording.value) {
                Log.d(TAG, "Ignoring duplicate startRecording call while already recording.")
                return
            }
            _isRecording.value = true
            stopRequested = false
            cancelRequested = false
        }

        _micSignalActive.value = false
        _recordingSeconds.value = 0
        _rmsLevel.value = 0f
        KhizrLatencyTracker.markStart(LatencyStage.MIC_INITIALIZATION)

        recordingJob?.cancel()
        recordingJob = scope.launch(Dispatchers.IO) {
            var recorder: AudioRecord? = null
            val pcmOut = ByteArrayOutputStream()
            var peakRms = 0f
            var rmsSum = 0.0
            var rmsFrameCount = 0
            var sustainedSignalDetected = false
            val startTimeMs = System.currentTimeMillis()
            var failed = false

            try {
                val minBufferSize = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT
                )
                if (minBufferSize == AudioRecord.ERROR || minBufferSize == AudioRecord.ERROR_BAD_VALUE) {
                    failed = true
                    withContext(Dispatchers.Main) {
                        onError("AudioRecord error: Unable to initialize 16kHz PCM audio buffer on this device.")
                    }
                    return@launch
                }

                val bufferSize = maxOf(minBufferSize * 2, 4096)
                recorder = createAudioRecord(bufferSize)
                if (recorder == null) {
                    failed = true
                    withContext(Dispatchers.Main) {
                        onError("AudioRecord error: Could not open microphone hardware. Verify RECORD_AUDIO permission.")
                    }
                    return@launch
                }

                synchronized(recorderLock) {
                    if (cancelRequested || !isActive) {
                        return@launch
                    }
                    activeRecorder = recorder
                }

                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    failed = true
                    withContext(Dispatchers.Main) {
                        onError("AudioRecord error: Microphone failed to enter RECORDSTATE_RECORDING (another app may hold the mic).")
                    }
                    return@launch
                }
                KhizrLatencyTracker.markEnd(LatencyStage.MIC_INITIALIZATION)

                val readBuffer = ShortArray(512)
                var noiseFloor = 0.003f
                var noiseSampleCount = 0
                var noiseSum = 0f
                var consecutiveActiveFrames = 0
                var firstActiveTimeMs = 0L
                var lastActiveTimeMs = 0L

                while (isActive && !stopRequested && !cancelRequested) {
                    val samplesRead = recorder.read(readBuffer, 0, readBuffer.size)
                    if (samplesRead > 0) {
                        val byteBuf = ByteArray(samplesRead * 2)
                        var sumSquares = 0.0
                        for (i in 0 until samplesRead) {
                            val sample = readBuffer[i]
                            sumSquares += sample.toDouble() * sample.toDouble()
                            byteBuf[i * 2] = (sample.toInt() and 0xFF).toByte()
                            byteBuf[i * 2 + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
                        }
                        pcmOut.write(byteBuf)

                        val rawRms = (sqrt(sumSquares / samplesRead) / 32768.0).toFloat()
                        if (rawRms > peakRms) peakRms = rawRms
                        rmsSum += rawRms
                        rmsFrameCount++

                        val now = System.currentTimeMillis()
                        val elapsedMs = now - startTimeMs
                        _recordingSeconds.value = (elapsedMs / 1000L).toInt()

                        // Calibrate ambient noise floor over the initial ~300ms
                        if (elapsedMs <= CALIBRATION_WINDOW_MS) {
                            noiseSum += rawRms
                            noiseSampleCount++
                            noiseFloor = (noiseSum / noiseSampleCount).coerceIn(0.0015f, 0.05f)
                        } else if (!sustainedSignalDetected && rawRms < noiseFloor * 1.4f) {
                            noiseFloor = (noiseFloor * 0.92f + rawRms * 0.08f).coerceIn(0.0015f, 0.05f)
                        }

                        val activeThreshold = maxOf(BASE_SIGNAL_RMS_THRESHOLD, noiseFloor * 2.8f)
                        val holdThreshold = maxOf(BASE_SIGNAL_RMS_THRESHOLD * 0.65f, noiseFloor * 1.7f)

                        val visualLevel = ((rawRms - noiseFloor * 0.6f).coerceAtLeast(0f) * 12f)
                            .coerceIn(0f, 1f)
                        _rmsLevel.value = visualLevel

                        if (rawRms >= activeThreshold) {
                            consecutiveActiveFrames++
                            if (!sustainedSignalDetected && consecutiveActiveFrames >= CONSECUTIVE_ACTIVE_FRAMES_REQUIRED) {
                                sustainedSignalDetected = true
                                firstActiveTimeMs = now
                                _micSignalActive.value = true
                            }
                            lastActiveTimeMs = now
                        } else {
                            consecutiveActiveFrames = 0
                            if (sustainedSignalDetected && rawRms >= holdThreshold) {
                                lastActiveTimeMs = now
                            }
                        }

                        if (sustainedSignalDetected &&
                            (now - firstActiveTimeMs) >= MIN_ACTIVE_SIGNAL_BEFORE_AUTO_STOP_MS &&
                            (now - lastActiveTimeMs) >= SILENCE_AUTO_STOP_MS
                        ) {
                            Log.d(TAG, "Auto-stopping recording after trailing silence.")
                            break
                        }

                        if (elapsedMs >= MAX_RECORDING_MS) {
                            Log.d(TAG, "Reached max recording duration.")
                            break
                        }
                    } else if (samplesRead < 0) {
                        if (!stopRequested && !cancelRequested) {
                            Log.w(TAG, "AudioRecord.read returned error code: $samplesRead")
                        }
                        break
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
                Log.e(TAG, "Audio recording failed", e)
                if (!cancelRequested) {
                    withContext(Dispatchers.Main) {
                        onError("AudioRecord error: ${e.localizedMessage ?: e.javaClass.simpleName}")
                    }
                }
                return@launch
            } finally {
                synchronized(recorderLock) {
                    val toRelease = recorder ?: activeRecorder
                    activeRecorder = null
                    if (toRelease != null) {
                        try {
                            if (toRelease.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                                toRelease.stop()
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Error stopping AudioRecord", e)
                        }
                        try {
                            toRelease.release()
                        } catch (e: Exception) {
                            Log.w(TAG, "Error releasing AudioRecord", e)
                        }
                    }
                    _isRecording.value = false
                }
                _rmsLevel.value = 0f
                _micSignalActive.value = false
                _recordingSeconds.value = 0
            }

            if (failed || cancelRequested) return@launch

            val rawPcmBytes = pcmOut.toByteArray()
            val durationMs = System.currentTimeMillis() - startTimeMs
            if (rawPcmBytes.size < MIN_PCM_BYTES) {
                withContext(Dispatchers.Main) {
                    onError("Recording too short (${durationMs}ms). Hold or speak for at least a second before stopping.")
                }
                return@launch
            }

            val normalizedPcm = normalizePcmIfQuiet(rawPcmBytes)
            val wavBytes = encodePcmToWav(normalizedPcm, SAMPLE_RATE_HZ, 1, 16)
            val avgRms = if (rmsFrameCount > 0) (rmsSum / rmsFrameCount).toFloat() else 0f
            val peakDbfs = computePeakDbfs(peakRms)

            val result = AudioCaptureResult(
                wavBytes = wavBytes,
                durationMs = durationMs,
                peakRms = peakRms,
                avgRms = avgRms,
                peakDbfs = peakDbfs,
                micSignalDetected = sustainedSignalDetected
            )
            withContext(Dispatchers.Main) {
                onComplete(result)
            }
        }
    }

    /** Stops recording cleanly and delivers the captured WAV audio for transcription. */
    fun stopAndSend() {
        stopRequested = true
        synchronized(recorderLock) {
            try {
                val rec = activeRecorder
                if (rec != null && rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Non-fatal stop() while ending capture", e)
            }
        }
    }

    /** Cancels recording and immediately unblocks AudioRecord hardware without callbacks. */
    fun cancel() {
        cancelRequested = true
        stopRequested = true
        synchronized(recorderLock) {
            try {
                val rec = activeRecorder
                if (rec != null && rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Non-fatal stop() during cancel", e)
            }
            _isRecording.value = false
        }
        recordingJob?.cancel()
        recordingJob = null
        _rmsLevel.value = 0f
        _micSignalActive.value = false
        _recordingSeconds.value = 0
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(bufferSize: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.DEFAULT
        )
        for (source in sources) {
            try {
                val candidate = AudioRecord(
                    source,
                    SAMPLE_RATE_HZ,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                    bufferSize
                )
                if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                    Log.d(TAG, "Initialized AudioRecord with source=$source")
                    return candidate
                }
                candidate.release()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to init AudioRecord for source=$source", e)
            }
        }
        return null
    }

    internal fun computePeakDbfs(peakRms: Float): Int {
        if (peakRms <= 0.00001f) return -100
        return (20.0 * log10(peakRms.toDouble())).roundToInt().coerceIn(-100, 0)
    }

    /**
     * Gently normalizes quiet 16-bit little-endian PCM recordings (capped at 8x gain)
     * so soft microphones produce clear audio for transcription.
     */
    internal fun normalizePcmIfQuiet(pcmData: ByteArray): ByteArray {
        val sampleCount = pcmData.size / 2
        if (sampleCount == 0) return pcmData

        var maxAbs = 0
        for (i in 0 until sampleCount) {
            val lo = pcmData[i * 2].toInt() and 0xFF
            val hi = pcmData[i * 2 + 1].toInt()
            val sample = (hi shl 8) or lo
            val magnitude = abs(sample)
            if (magnitude > maxAbs) maxAbs = magnitude
        }

        if (maxAbs < 40 || maxAbs >= 12_000) return pcmData

        val gain = (22_000f / maxAbs.toFloat()).coerceIn(1f, 8f)
        val out = ByteArray(pcmData.size)
        for (i in 0 until sampleCount) {
            val lo = pcmData[i * 2].toInt() and 0xFF
            val hi = pcmData[i * 2 + 1].toInt()
            val sample = (hi shl 8) or lo
            val scaled = (sample * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i * 2] = (scaled and 0xFF).toByte()
            out[i * 2 + 1] = ((scaled shr 8) and 0xFF).toByte()
        }
        return out
    }

    internal fun encodePcmToWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(chunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        return header + pcmData
    }
}
