package com.example.engine

import android.content.Context
import com.example.data.db.HistoryRepository
import com.example.data.models.ModelManager
import com.example.data.models.TinyAsrCatalog
import com.example.data.prefs.PreferencesManager
import com.example.data.prefs.ScriptConversionMode
import com.example.data.prefs.UserSettings
import com.example.text.UzbekScriptConverter
import com.example.text.VoiceCommandParser
import com.example.util.CrashReporter
import com.example.util.HapticHelper
import com.example.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

sealed interface DictationStatus {
    data object Idle : DictationStatus
    data object Listening : DictationStatus
    data object Processing : DictationStatus
    data object NoSpeech : DictationStatus
    data object MissingMicPermission : DictationStatus
    data object MissingModel : DictationStatus
    data object NativeEngineMissing : DictationStatus
    data class Error(val message: String) : DictationStatus
}

data class DictationSnapshot(
    val status: DictationStatus = DictationStatus.Idle,
    val partialText: String = "",
    val finalText: String = "",
    val wordTimestamps: List<WordTimestamp> = emptyList(),
    val amplitude: Float = 0f,
    val activeSource: String = "in_app",
)

/**
 * Shared coordinator for both in-app dictation and the floating microphone bubble.
 * Never loads native libraries or models on startup; loads lazily on first tap.
 */
class DictationSessionManager(
    private val context: Context,
    private val engine: TinyAsrEngine,
    private val modelManager: ModelManager,
    private val preferences: PreferencesManager,
    private val historyRepository: HistoryRepository,
    private val voiceCommandParser: VoiceCommandParser,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val recorder = AudioRecorderController()

    private val _state = MutableStateFlow(DictationSnapshot())
    val state: StateFlow<DictationSnapshot> = _state.asStateFlow()

    val engineAvailable: StateFlow<Boolean> = engine.engineAvailable
    val lastLoadError: StateFlow<String?> = engine.lastLoadError

    private var recordJob: Job? = null
    private var startTimestampMs: Long = 0L
    private val finalizationStarted = AtomicBoolean(false)
    private val activeCallback = CallbackSlot<(String) -> Unit>()
    @Volatile private var discardRequestedSource: String? = null
    private var imeDiscardJob: Job? = null
    private var imeRestartJob: Job? = null

    init {
        scope.launch {
            recorder.amplitude.collect { level ->
                _state.value = _state.value.copy(amplitude = level)
            }
        }
    }

    val isNativeAvailable: Boolean
        get() = engine.isNativeAvailable

    fun startOrStop(
        source: String,
        onFinalResult: ((String) -> Unit)? = null,
    ) {
        if (_state.value.status is DictationStatus.Listening) {
            stopAndFinalize()
        } else {
            start(source, onFinalResult)
        }
    }

    fun start(
        source: String,
        onFinalResult: ((String) -> Unit)? = null,
    ) {
        if (source == "ime") {
            val pendingDiscard = imeDiscardJob
            if (pendingDiscard?.isActive == true) {
                if (imeRestartJob?.isActive != true) {
                    imeRestartJob = scope.launch {
                        awaitImeDiscardBeforeRestart(pendingDiscard)
                        imeRestartJob = null
                        if (discardRequestedSource != "ime") start(source, onFinalResult)
                    }
                }
                return
            }

            // A final callback can request the next phrase before the current recording
            // coroutine has returned. Never overlap AudioRecord sessions.
            val previousSession = recordJob
            if (previousSession?.isActive == true &&
                _state.value.status !is DictationStatus.Listening &&
                _state.value.status !is DictationStatus.Processing
            ) {
                if (imeRestartJob?.isActive != true) {
                    imeRestartJob = scope.launch {
                        awaitImeDiscardBeforeRestart(previousSession)
                        imeRestartJob = null
                        if (discardRequestedSource != "ime") start(source, onFinalResult)
                    }
                }
                return
            }
        }

        if (_state.value.status is DictationStatus.Listening ||
            _state.value.status is DictationStatus.Processing
        ) {
            return
        }

        if (!PermissionHelper.hasRecordAudio(context)) {
            _state.value = _state.value.copy(status = DictationStatus.MissingMicPermission)
            return
        }

        activeCallback.set(onFinalResult)
        discardRequestedSource = null
        if (source == "ime") _state.value = _state.value.copy(activeSource = source)
        recordJob?.cancel()
        recordJob = scope.launch {
            val settings = preferences.settings.first()
            HapticHelper.tick(context, settings.hapticFeedback)

            // Lazy native library load: ONLY invoked when the user starts recognition.
            val nativeReady = engine.ensureNativeLoaded()
            if (!nativeReady) {
                _state.value = _state.value.copy(
                    status = DictationStatus.NativeEngineMissing,
                    partialText = "",
                    activeSource = source,
                )
                return@launch
            }

            // Extract bundled uz.tzf.gz & silero_vad.onnx.gz once if present in APK assets.
            modelManager.ensureBundledModelsExtracted()

            val modelFile = modelManager.modelFileByCode(settings.activeLanguageCode)
            val vadFile = modelManager.vadFile()

            if (modelFile == null) {
                _state.value = _state.value.copy(
                    status = DictationStatus.MissingModel,
                    activeSource = source,
                )
                return@launch
            }

            if (vadFile == null) {
                val msg = "Silero VAD model missing (silero_vad.onnx)"
                CrashReporter.appendError(context, "DictationSessionManager.start", msg)
                _state.value = _state.value.copy(
                    status = DictationStatus.Error(msg),
                    activeSource = source,
                )
                return@launch
            }

            val loaded = engine.loadModel(modelFile.absolutePath, vadFile.absolutePath)
            if (!loaded) {
                val reason = engine.lastLoadError.value ?: "Failed to initialize tinyasr model"
                _state.value = _state.value.copy(
                    status = DictationStatus.Error(reason),
                    activeSource = source,
                )
                return@launch
            }

            finalizationStarted.set(false)
            val sessionOk = engine.start(
                languageCode = settings.activeLanguageCode,
                beam = 4,
                lowCpu = false,
            )
            if (!sessionOk) {
                val reason = engine.lastLoadError.value ?: "Failed to create tinyasr session"
                _state.value = _state.value.copy(
                    status = DictationStatus.Error(reason),
                    activeSource = source,
                )
                return@launch
            }

            startTimestampMs = System.currentTimeMillis()
            _state.value = _state.value.copy(
                status = DictationStatus.Listening,
                partialText = "",
                activeSource = source,
            )

            try {
                recorder.recordStream(
                    silenceTimeoutMs = silenceTimeoutForSource(source, settings.silenceTimeoutSec * 1000L),
                    stopAfterSilenceWithoutSpeech = stopAfterSilenceWithoutSpeech(source),
                    onChunk = { samples, count ->
                        val partial = engine.push(samples, count)
                        if (partial != null && partial.text.isNotBlank()) {
                            val processed = postProcess(partial.text, settings, source)
                            _state.value = _state.value.copy(
                                partialText = processed,
                                wordTimestamps = partial.words,
                            )
                        }
                    },
                    onSilenceTimeout = {
                        finalizeInternal(settings, source)
                    },
                )
            } catch (e: Throwable) {
                CrashReporter.appendError(
                    context = context,
                    source = "DictationSessionManager.recordStream",
                    message = e.localizedMessage ?: "Audio recording error",
                    throwable = e,
                )
                _state.value = _state.value.copy(
                    status = DictationStatus.Error(e.localizedMessage.orEmpty()),
                )
            }
        }
    }

    /**
     * Stops an IME-owned session without committing text, saving history, or invoking
     * the final-result callback. Existing in-app and bubble flows are unchanged.
     */
    fun stopAndDiscard(source: String) {
        if (source == "ime") {
            imeRestartJob = cancelImeRestartBeforeDiscard(imeRestartJob)
        }
        if (!shouldDiscardImeResult(_state.value.activeSource, source)) return
        if (imeDiscardJob?.isActive == true) return
        discardRequestedSource = source
        activeCallback.clear()
        val jobBeingDiscarded = recordJob
        recorder.stop()
        imeDiscardJob = scope.launch {
            // Keep stopping only the session captured above. A later IME start waits
            // for this job and cannot replace recordJob while this loop is running.
            while (jobBeingDiscarded?.isActive == true) {
                recorder.stop()
                delay(40)
            }
            if (recordJob === jobBeingDiscarded && discardRequestedSource == source) {
                if (_state.value.status is DictationStatus.Listening) {
                    runCatching { engine.finish() }
                }
                _state.value = _state.value.copy(
                    status = DictationStatus.Idle,
                    partialText = "",
                    wordTimestamps = emptyList(),
                    activeSource = "in_app",
                )
                recordJob = null
                discardRequestedSource = null
                finalizationStarted.set(false)
            }
        }
    }

    fun stopAndFinalize() {
        recorder.stop()
        scope.launch {
            // Wait for AudioRecord to stop and queued PCM to be decoded in order.
            recordJob?.join()
            if (_state.value.status is DictationStatus.Listening && !finalizationStarted.get()) {
                val settings = preferences.settings.first()
                HapticHelper.tick(context, settings.hapticFeedback)
                if (!engine.isNativeAvailable) {
                    _state.value = _state.value.copy(status = DictationStatus.NativeEngineMissing)
                    return@launch
                }
                finalizeInternal(settings, _state.value.activeSource)
            }
        }
    }

    private suspend fun finalizeInternal(settings: UserSettings, source: String) {
        if (discardRequestedSource == source) {
            if (!finalizationStarted.compareAndSet(false, true)) return
            _state.value = _state.value.copy(status = DictationStatus.Processing)
            runCatching { engine.finish() }
            _state.value = _state.value.copy(
                status = DictationStatus.Idle,
                partialText = "",
                wordTimestamps = emptyList(),
                activeSource = "in_app",
            )
            discardRequestedSource = null
            return
        }
        if (!finalizationStarted.compareAndSet(false, true)) return
        if (_state.value.status is DictationStatus.Processing) return
        _state.value = _state.value.copy(status = DictationStatus.Processing)

        val result = engine.finish()
        val rawText = result?.text?.trim().orEmpty()
        if (rawText.isBlank()) {
            activeCallback.clear()
            _state.value = _state.value.copy(
                status = DictationStatus.NoSpeech,
                partialText = "",
            )
            return
        }

        val processed = postProcess(rawText, settings, source)
        val durationMs = (System.currentTimeMillis() - startTimestampMs).coerceAtLeast(0L)
        val langInfo = TinyAsrCatalog.findByCode(settings.activeLanguageCode)

        val mergedText = if (source == "in_app" && _state.value.finalText.isNotBlank()) {
            "${_state.value.finalText.trimEnd()} $processed"
        } else {
            processed
        }

        _state.value = _state.value.copy(
            status = DictationStatus.Idle,
            partialText = "",
            finalText = if (source == "in_app") mergedText else processed,
            wordTimestamps = result?.words.orEmpty(),
        )

        if (source == "in_app") {
            preferences.saveDraftTranscript(mergedText)
        }

        if (settings.historyEnabled) {
            historyRepository.save(
                text = processed,
                languageCode = settings.activeLanguageCode,
                languageName = langInfo?.displayName ?: settings.activeLanguageCode,
                durationMs = durationMs,
                source = source,
            )
        }

        // Clear before invoking: the callback may synchronously queue the next IME session.
        activeCallback.take()?.invoke(processed)
    }

    private fun postProcess(text: String, settings: UserSettings, source: String): String {
        var result = text
        if (settings.voiceCommandsEnabled) {
            result = voiceCommandParser.parse(
                input = result,
                languageCode = settings.activeLanguageCode,
                autoCapitalize = settings.autoCapitalization,
            )
        }
        // IME output preserves the user's exact new Uzbek Latin letters (ş ç ö ğ).
        // Explicit script conversion remains available to the in-app and bubble flows.
        if (source != "ime" && settings.activeLanguageCode.startsWith("uz")) {
            result = when (settings.scriptConversionMode) {
                ScriptConversionMode.NONE -> result
                ScriptConversionMode.TO_LATIN -> UzbekScriptConverter.cyrillicToLatin(result)
                ScriptConversionMode.TO_CYRILLIC -> UzbekScriptConverter.latinToCyrillic(result)
            }
        }
        return result
    }

    fun restoreDraft(text: String) {
        if (_state.value.finalText.isEmpty() && text.isNotEmpty()) {
            _state.value = _state.value.copy(finalText = text)
        }
    }

    fun clearTranscript() {
        _state.value = _state.value.copy(
            finalText = "",
            partialText = "",
            wordTimestamps = emptyList(),
            status = DictationStatus.Idle,
        )
        scope.launch { preferences.saveDraftTranscript("") }
    }

    fun convertTranscriptScript(toCyrillic: Boolean) {
        val current = _state.value.finalText
        if (current.isBlank()) return
        val converted = if (toCyrillic) {
            UzbekScriptConverter.latinToCyrillic(current)
        } else {
            UzbekScriptConverter.cyrillicToLatin(current)
        }
        _state.value = _state.value.copy(finalText = converted)
        scope.launch { preferences.saveDraftTranscript(converted) }
    }

    fun dismissTransientStatus() {
        if (_state.value.status !is DictationStatus.Listening &&
            _state.value.status !is DictationStatus.Processing
        ) {
            _state.value = _state.value.copy(status = DictationStatus.Idle)
        }
    }
}
