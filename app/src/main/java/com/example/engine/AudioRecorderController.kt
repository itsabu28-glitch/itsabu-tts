package com.example.engine

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/** Reads/copies PCM into an unlimited queue; a separate coroutine decodes chunks in order. */
class AudioRecorderController {
    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    @Volatile private var isRecordingFlag = false

    @SuppressLint("MissingPermission")
    suspend fun recordStream(
        silenceTimeoutMs: Long,
        onChunk: suspend (samples: FloatArray, count: Int) -> Unit,
        onSilenceTimeout: suspend () -> Unit,
        stopAfterSilenceWithoutSpeech: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val sampleRate = SAMPLE_RATE_HZ
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) throw IllegalStateException("AudioRecord unavailable on this device")
        // PCM16 mono: 16,000 samples/sec * 2 bytes * 2 seconds.
        val bufferSize = maxOf(minBuf, sampleRate * 2 * 2)
        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize,
        )
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            throw IllegalStateException("AudioRecord failed to initialize")
        }

        val shortBuffer = ShortArray(CHUNK_SAMPLES)
        val chunks = Channel<FloatArray>(Channel.UNLIMITED)
        var sawSpeech = false
        var lastSpeechMs = System.currentTimeMillis()
        var silenceReached = false
        isRecordingFlag = true
        try {
            coroutineScope {
                val consumer = launch(Dispatchers.IO) {
                    for (chunk in chunks) onChunk(chunk, chunk.size)
                }
                try {
                    audioRecord.startRecording()
                    while (currentCoroutineContext().isActive && isRecordingFlag) {
                        val read = audioRecord.read(shortBuffer, 0, shortBuffer.size)
                        if (read > 0) {
                            val copiedChunk = FloatArray(read)
                            var sumSquares = 0.0
                            for (i in 0 until read) {
                                val normalized = shortBuffer[i] / 32768.0f
                                copiedChunk[i] = normalized
                                sumSquares += (normalized * normalized).toDouble()
                            }
                            val rms = sqrt(sumSquares / read).toFloat()
                            val level = (rms * 5.2f).coerceIn(0f, 1f)
                            _amplitude.value = _amplitude.value * 0.55f + level * 0.45f
                            val now = System.currentTimeMillis()
                            if (rms > SPEECH_RMS_THRESHOLD) {
                                sawSpeech = true
                                lastSpeechMs = now
                            }
                            chunks.send(copiedChunk)
                            if ((sawSpeech || stopAfterSilenceWithoutSpeech) && (now - lastSpeechMs) >= silenceTimeoutMs) {
                                silenceReached = true
                                break
                            }
                        } else if (read < 0) {
                            throw IllegalStateException("AudioRecord.read failed: $read")
                        }
                    }
                } finally {
                    isRecordingFlag = false
                    _amplitude.value = 0f
                    chunks.close()
                    runCatching { audioRecord.stop() }
                    audioRecord.release()
                }
                // Wait for every accepted chunk to be decoded before returning.
                consumer.join()
            }
        } finally {
            isRecordingFlag = false
            _amplitude.value = 0f
            chunks.close()
        }
        if (silenceReached) onSilenceTimeout()
    }

    fun stop() { isRecordingFlag = false }

    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        private const val CHUNK_SAMPLES = 1_600
        private const val SPEECH_RMS_THRESHOLD = 0.022f
    }
}
