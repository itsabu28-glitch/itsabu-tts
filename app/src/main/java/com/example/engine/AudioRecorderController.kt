package com.example.engine

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/**
 * Streams mono 16 kHz float PCM audio normalized to [-1.0, 1.0] from [AudioRecord].
 * Emits smoothed RMS audio amplitude for the live waveform & floating bubble pulse,
 * and triggers `onSilenceTimeout` after speech stops for `silenceTimeoutMs`.
 */
class AudioRecorderController {

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    @Volatile
    private var isRecordingFlag = false

    @SuppressLint("MissingPermission")
    suspend fun recordStream(
        silenceTimeoutMs: Long,
        onChunk: suspend (samples: FloatArray, count: Int) -> Unit,
        onSilenceTimeout: suspend () -> Unit,
    ) = withContext(Dispatchers.IO) {
        val sampleRate = SAMPLE_RATE_HZ
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            throw IllegalStateException("AudioRecord unavailable on this device")
        }

        val bufferSize = maxOf(minBuf, CHUNK_SAMPLES * 2 * 2)
        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
        )
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            throw IllegalStateException("AudioRecord failed to initialize")
        }

        val shortBuffer = ShortArray(CHUNK_SAMPLES)
        val floatBuffer = FloatArray(CHUNK_SAMPLES)

        var sawSpeech = false
        var lastSpeechMs = System.currentTimeMillis()
        isRecordingFlag = true

        try {
            audioRecord.startRecording()
            while (currentCoroutineContext().isActive && isRecordingFlag) {
                val read = audioRecord.read(shortBuffer, 0, shortBuffer.size)
                if (read > 0) {
                    var sumSquares = 0.0
                    for (i in 0 until read) {
                        val normalized = shortBuffer[i] / 32768.0f
                        floatBuffer[i] = normalized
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

                    onChunk(floatBuffer, read)

                    if (sawSpeech && (now - lastSpeechMs) >= silenceTimeoutMs) {
                        onSilenceTimeout()
                        break
                    }
                }
            }
        } finally {
            isRecordingFlag = false
            _amplitude.value = 0f
            runCatching { audioRecord.stop() }
            audioRecord.release()
        }
    }

    fun stop() {
        isRecordingFlag = false
    }

    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        private const val CHUNK_SAMPLES = 1_600 // 100 ms @ 16 kHz mono float PCM
        private const val SPEECH_RMS_THRESHOLD = 0.022f
    }
}
