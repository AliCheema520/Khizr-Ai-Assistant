package com.example.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Build
import android.util.Log
import com.example.model.KhizrVoiceCatalog
import com.example.model.KhizrVoiceOption
import com.example.model.LanguageMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.SpeechMetadata
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

private const val TAG = "KhizrNeuralTts"

/**
 * Primary Gemini TTS speech engine for KHIZR via Firebase AI Logic.
 * Supports genuine Male (`Algenib`, `Charon`, `Orus`, `Puck`) and Female
 * (`Aoede`, `Kore`, `Zephyr`, `Despina`) prebuilt Gemini voices.
 */
@OptIn(PublicPreviewAPI::class)
class KhizrNeuralTtsFallback {

    companion object {
        const val PRIMARY_VOICE_NAME = "Algenib"
        const val PRIMARY_TTS_MODEL = "gemini-3.8-flash-tts"
        const val FALLBACK_TTS_MODEL = "gemini-3.8-flash-lite-tts"
        private const val DEFAULT_SAMPLE_RATE_HZ = 24_000
        private const val MAX_NEURAL_TTS_CHARS = 1_400
        internal const val FIRST_AUDIO_TIMEOUT_PRIMARY_MS = 10_000L
        internal const val FIRST_AUDIO_TIMEOUT_FALLBACK_MS = 12_000L
        private const val STREAM_REQUEST_TIMEOUT_MS = 120_000L
    }

    private data class PcmChunk(
        val sampleRateHz: Int,
        val pcmBytes: ByteArray
    )

    private val trackLock = Any()
    private var activeAudioTrack: AudioTrack? = null

    private val modelCacheLock = Any()
    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private fun obtainTtsModel(modelName: String, voiceId: String): GenerativeModel {
        val resolvedVoice = KhizrVoiceCatalog.resolveOrDefault(voiceId).id
        val cacheKey = "$modelName:$resolvedVoice"
        return synchronized(modelCacheLock) {
            modelCache.getOrPut(cacheKey) {
                Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        responseModalities = listOf(ResponseModality.AUDIO)
                        speechConfig = SpeechConfig(
                            voice = Voice(resolvedVoice)
                        )
                    },
                    requestOptions = RequestOptions(timeoutInMillis = STREAM_REQUEST_TIMEOUT_MS)
                )
            }
        }
    }

    /** Pre-initializes the selected voice's Gemini TTS model clients off the main thread. */
    suspend fun warmUp(voiceId: String = PRIMARY_VOICE_NAME) = withContext(Dispatchers.IO) {
        runCatching {
            obtainTtsModel(PRIMARY_TTS_MODEL, voiceId)
            obtainTtsModel(FALLBACK_TTS_MODEL, voiceId)
        }.onFailure { err ->
            Log.d(TAG, "Gemini TTS warmUp deferred ($voiceId): ${err.message}")
        }
    }

    /**
     * Synthesizes [text] with the selected genuine Gemini [voiceOption] and streams PCM audio into
     * Android [AudioTrack] on the Media stream.
     */
    suspend fun synthesizeAndPlay(
        text: String,
        languageMode: LanguageMode,
        speechRate: Float,
        voiceOption: KhizrVoiceOption = KhizrVoiceCatalog.DEFAULT_VOICE,
        onPlaybackStarted: () -> Unit
    ) = withContext(Dispatchers.IO) {
        val clipped = text.trim().take(MAX_NEURAL_TTS_CHARS)
        if (clipped.isEmpty()) return@withContext

        val speechPayload = KhizrPronunciation.formatForGeminiTts(clipped, languageMode, voiceOption)
        if (speechPayload.transcript.isBlank()) return@withContext

        val promptContent = Content(
            parts = listOf(
                TextPart(
                    text = speechPayload.transcript,
                    speechMetadata = SpeechMetadata(style = speechPayload.style)
                )
            )
        )

        var playbackNotified = false
        val notifyStarted = {
            if (!playbackNotified) {
                playbackNotified = true
                onPlaybackStarted()
            }
        }

        val primaryModel = obtainTtsModel(PRIMARY_TTS_MODEL, voiceOption.id)
        try {
            streamAndPlay(
                model = primaryModel,
                voiceLabel = voiceOption.id,
                prompt = promptContent,
                speechRate = speechRate,
                firstAudioTimeoutMs = FIRST_AUDIO_TIMEOUT_PRIMARY_MS,
                onFirstChunkPlayed = notifyStarted
            )
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (playbackNotified) {
                throw IllegalStateException("${voiceOption.displayName} voice stream timed out waiting for audio.", e)
            }
            Log.w(TAG, "Primary ${voiceOption.id} TTS timed out before first chunk; failing over to $FALLBACK_TTS_MODEL", e)
            playWithFallbackModel(voiceOption, promptContent, speechRate, notifyStarted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (playbackNotified || !isTransientFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary ${voiceOption.id} TTS hit transient error; failing over to $FALLBACK_TTS_MODEL", e)
            playWithFallbackModel(voiceOption, promptContent, speechRate, notifyStarted)
        }
    }

    private suspend fun playWithFallbackModel(
        voiceOption: KhizrVoiceOption,
        prompt: Content,
        speechRate: Float,
        onFirstChunkPlayed: () -> Unit
    ) {
        val fallbackModel = obtainTtsModel(FALLBACK_TTS_MODEL, voiceOption.id)
        streamAndPlay(
            model = fallbackModel,
            voiceLabel = voiceOption.id,
            prompt = prompt,
            speechRate = speechRate,
            firstAudioTimeoutMs = FIRST_AUDIO_TIMEOUT_FALLBACK_MS,
            onFirstChunkPlayed = onFirstChunkPlayed
        )
    }

    private suspend fun streamAndPlay(
        model: GenerativeModel,
        voiceLabel: String,
        prompt: Content,
        speechRate: Float,
        firstAudioTimeoutMs: Long,
        onFirstChunkPlayed: () -> Unit
    ) = coroutineScope {
        val audioQueue = Channel<PcmChunk>(Channel.UNLIMITED)
        val firstAudioArrived = CompletableDeferred<Unit>()
        var track: AudioTrack? = null

        val producerJob = launch {
            var receivedAnyAudio = false
            try {
                model.generateContentStream(prompt).collect { chunk ->
                    coroutineContext.ensureActive()
                    val parts = chunk.candidates.firstOrNull()?.content?.parts.orEmpty()
                    for (part in parts) {
                        if (part is InlineDataPart && part.inlineData.isNotEmpty()) {
                            val pcmChunk = stripWavHeaderIfPresent(part.inlineData, part.mimeType)
                            if (pcmChunk.isEmpty()) continue
                            receivedAnyAudio = true
                            val rate = parsePcmSampleRate(part.mimeType)
                            audioQueue.trySend(PcmChunk(rate, pcmChunk))
                            firstAudioArrived.complete(Unit)
                        }
                    }
                }

                // If streaming yielded no audio parts, try unary once.
                if (!receivedAnyAudio) {
                    coroutineContext.ensureActive()
                    val unary = model.generateContent(prompt)
                    val part = unary.candidates.firstOrNull()?.content?.parts
                        ?.filterIsInstance<InlineDataPart>()
                        ?.firstOrNull { it.inlineData.isNotEmpty() }
                        ?: throw IllegalStateException("Gemini $voiceLabel voice returned empty audio.")

                    val pcm = stripWavHeaderIfPresent(part.inlineData, part.mimeType)
                    if (pcm.isEmpty()) {
                        throw IllegalStateException("Gemini $voiceLabel voice returned empty audio payload.")
                    }
                    val rate = parsePcmSampleRate(part.mimeType)
                    audioQueue.trySend(PcmChunk(rate, pcm))
                    firstAudioArrived.complete(Unit)
                }
            } finally {
                audioQueue.close()
            }
        }

        var flushOnRelease = true
        try {
            withTimeout(firstAudioTimeoutMs) {
                firstAudioArrived.await()
            }

            for (chunk in audioQueue) {
                coroutineContext.ensureActive()
                if (track == null) {
                    track = createInitializedTrack(chunk.sampleRateHz, speechRate)
                    synchronized(trackLock) {
                        activeAudioTrack = track
                    }
                    track?.play()
                    onFirstChunkPlayed()
                    Log.d(
                        TAG,
                        "Started $voiceLabel stream (rate=${chunk.sampleRateHz})"
                    )
                }
                writePcmInChunks(track!!, chunk.pcmBytes)
            }

            producerJob.join()
            coroutineContext.ensureActive()
            flushOnRelease = false
            try {
                track?.stop()
            } catch (_: Exception) {
            }
        } finally {
            producerJob.cancel()
            audioQueue.close()
            track?.let { releaseTrackSafely(it, flush = flushOnRelease) }
        }
    }

    private suspend fun writePcmInChunks(track: AudioTrack, pcmBytes: ByteArray) {
        val chunkSize = 4800
        var offset = 0
        while (offset < pcmBytes.size) {
            coroutineContext.ensureActive()
            val toWrite = minOf(chunkSize, pcmBytes.size - offset)
            val written = track.write(pcmBytes, offset, toWrite, AudioTrack.WRITE_BLOCKING)
            if (written < 0) {
                Log.w(TAG, "AudioTrack.write returned error=$written")
                break
            }
            if (written == 0) break
            offset += written
        }
    }

    private fun createInitializedTrack(sampleRateHz: Int, speechRate: Float): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf == AudioTrack.ERROR || minBuf == AudioTrack.ERROR_BAD_VALUE) {
            throw IllegalStateException("Device audio output buffer could not be initialized.")
        }

        val bufferSize = maxOf(minBuf * 2, 8192)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val audioFormat = AudioFormat.Builder()
            .setSampleRate(sampleRateHz)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(audioAttributes)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            throw IllegalStateException("AudioTrack failed to initialize for Algenib playback.")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val safeSpeed = speechRate.coerceIn(0.75f, 1.30f)
            if (kotlin.math.abs(safeSpeed - 1.0f) > 0.03f) {
                try {
                    track.playbackParams = PlaybackParams().setSpeed(safeSpeed)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not apply AudioTrack playback speed=$safeSpeed", e)
                }
            }
        }
        return track
    }

    private fun releaseTrackSafely(track: AudioTrack, flush: Boolean = true) {
        synchronized(trackLock) {
            if (activeAudioTrack === track) {
                activeAudioTrack = null
            }
        }
        if (flush) {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                    track.stop()
                }
            } catch (_: Exception) {
            }
        }
        try {
            track.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing AudioTrack", e)
        }
    }

    /** Immediately halts active AudioTrack playback. Safe to call from any thread. */
    fun stopPlayback() {
        synchronized(trackLock) {
            val track = activeAudioTrack ?: return
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                    track.stop()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Non-fatal error stopping AudioTrack", e)
            }
        }
    }

    /**
     * Strips any RIFF/WAVE header if the backend returned `audio/wav` so raw 16-bit PCM
     * samples can be written directly into [AudioTrack] without an audible header click.
     */
    internal fun stripWavHeaderIfPresent(bytes: ByteArray, mimeType: String?): ByteArray {
        val looksLikeRiff = bytes.size >= 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()

        if (!looksLikeRiff && mimeType?.contains("wav", ignoreCase = true) != true) {
            return bytes
        }
        if (!looksLikeRiff) return bytes

        var offset = 12
        while (offset + 8 <= bytes.size) {
            val id0 = bytes[offset].toInt().toChar()
            val id1 = bytes[offset + 1].toInt().toChar()
            val id2 = bytes[offset + 2].toInt().toChar()
            val id3 = bytes[offset + 3].toInt().toChar()
            val chunkSize = ByteBuffer.wrap(bytes, offset + 4, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .int
            if (id0 == 'd' && id1 == 'a' && id2 == 't' && id3 == 'a') {
                val dataStart = offset + 8
                val safeEnd = if (chunkSize > 0) minOf(bytes.size, dataStart + chunkSize) else bytes.size
                return bytes.copyOfRange(dataStart, safeEnd)
            }
            if (chunkSize < 0) break
            val paddedSize = chunkSize + (chunkSize and 1)
            offset += 8 + paddedSize
        }
        return bytes.copyOfRange(44, bytes.size)
    }

    internal fun parsePcmSampleRate(mimeType: String?): Int {
        if (mimeType.isNullOrBlank()) return DEFAULT_SAMPLE_RATE_HZ
        val match = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE).find(mimeType)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8_000, 48_000)
            ?: DEFAULT_SAMPLE_RATE_HZ
    }

    private fun isTransientFailure(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase()
        if ("not initialized" in msg || "app check" in msg || "401" in msg || "403" in msg) {
            return false
        }
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            return "429" in msg || "500" in msg || "503" in msg || "504" in msg ||
                "404" in msg || "not found" in msg || "unavailable" in msg ||
                "overloaded" in msg || "quota" in msg
        }
        return false
    }
}
