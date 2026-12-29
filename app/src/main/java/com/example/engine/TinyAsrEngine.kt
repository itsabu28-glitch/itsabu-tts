package com.example.engine

import android.content.Context
import android.util.Log
import com.example.data.models.ModelManager
import com.example.util.CrashReporter
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile
import java.util.concurrent.Executors

/**
 * Resolve a user-facing language or bundle code to a language present in the model.
 * Returns null for unsupported input; never silently falls back to language index zero.
 */
internal fun resolveTinyAsrLanguage(requestedCode: String, modelLanguages: List<String>): String? {
    val requested = requestedCode.trim()
    if (requested.isEmpty() || modelLanguages.isEmpty()) return null
    modelLanguages.firstOrNull { it.equals(requested, ignoreCase = true) }?.let { return it }
    if (requested.equals("uz", ignoreCase = true)) {
        modelLanguages.firstOrNull { it.equals("uz-Latn", ignoreCase = true) }?.let { return it }
    }
    val firstBundleCode = requested.substringBefore('-').trim()
    if (firstBundleCode.isNotEmpty()) {
        modelLanguages.firstOrNull { it.equals(firstBundleCode, ignoreCase = true) }?.let { return it }
    }
    return null
}

data class WordTimestamp(
    val word: String,
    val startSec: Float,
    val endSec: Float,
)

data class RecognitionResult(
    val text: String,
    val isFinal: Boolean,
    val speechDetected: Boolean = true,
    val vadProbability: Float = 0f,
    val language: String? = null,
    val endOfUtterance: Boolean = false,
    val words: List<WordTimestamp> = emptyList(),
)

data class EngineSelfTestReport(
    val libraryLoaded: Boolean,
    val modelsLoaded: Boolean,
    val languageCount: Int,
    val languages: List<String>,
    val tinyAsrVersion: Int?,
    val soFileInApk: Boolean = false,
    val nativeLibraryDir: String = "",
    val uzAssetPresent: Boolean = false,
    val vadAssetPresent: Boolean = false,
    val uzAssetReadInfo: String = "not recorded",
    val vadAssetReadInfo: String = "not recorded",
    val errorMessage: String? = null,
) {
    val modelsInAssets: Boolean
        get() = uzAssetPresent && vadAssetPresent

    fun toDisplayText(): String = buildString {
        appendLine("libtinyasr_jni.so in APK: ${if (soFileInApk) "YES" else "NO"}")
        appendLine("nativeLibraryDir: ${nativeLibraryDir.ifBlank { "(unknown)" }}")
        appendLine(
            "Models in assets: ${if (modelsInAssets) "YES" else "NO"} " +
                "(uz.tzf.gz/uz.tzf: ${if (uzAssetPresent) "YES" else "NO"}, " +
                "silero_vad.onnx.gz/silero_vad.onnx: ${if (vadAssetPresent) "YES" else "NO"})",
        )
        appendLine("uz model asset read: $uzAssetReadInfo")
        appendLine("Silero VAD asset read: $vadAssetReadInfo")
        appendLine("Library loaded: ${if (libraryLoaded) "YES" else "NO"}")
        appendLine("Models loaded: ${if (modelsLoaded) "YES" else "NO"}")
        appendLine("Languages: $languageCount${if (languages.isNotEmpty()) " (${languages.joinToString(", ")})" else ""}")
        appendLine("tinyasr version: ${tinyAsrVersion?.toString() ?: "N/A"}")
        if (!errorMessage.isNullOrBlank()) {
            appendLine("Error: $errorMessage")
        }
    }.trimEnd()
}

/**
 * Lazy, crash-safe JNI wrapper around `dkaraush/tinyasr` (`app/src/main/cpp/tinyasr_jni.c`).
 *
 * - Never calls `System.loadLibrary` during Application or MainActivity startup.
 * - Executes every native call on a dedicated single-thread coroutine dispatcher so native
 *   work never runs on the main thread and calls are serialized.
 * - Logs real exceptions and stack traces to [CrashReporter] if native loading or model
 *   initialization fails.
 */
class TinyAsrEngine(private val context: Context) {

    private val nativeDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "tinyasr-native").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private var modelsHandle: Long = 0L
    private var sessionHandle: Long = 0L
    private var loadedAsrPath: String? = null
    private var loadedVadPath: String? = null

    private val committedWords = mutableListOf<WordTimestamp>()
    private var latestPartialWords: List<WordTimestamp> = emptyList()
    private var latestDetectedLanguage: String? = null

    @Volatile
    private var loadAttempted = false

    private val _engineAvailable = MutableStateFlow(false)
    val engineAvailable: StateFlow<Boolean> = _engineAvailable.asStateFlow()

    private val _lastLoadError = MutableStateFlow<String?>(null)
    val lastLoadError: StateFlow<String?> = _lastLoadError.asStateFlow()

    val isNativeAvailable: Boolean
        get() = _engineAvailable.value

    val hasAttemptedLoad: Boolean
        get() = loadAttempted

    val isModelLoaded: Boolean
        get() = modelsHandle != 0L

    /**
     * Lazily loads `libtinyasr_jni.so` strictly on demand. Safe against
     * [UnsatisfiedLinkError] and any other [Throwable].
     */
    fun ensureNativeLoaded(): Boolean {
        if (_engineAvailable.value) return true
        synchronized(this) {
            if (_engineAvailable.value) return true
            loadAttempted = true
            return try {
                System.loadLibrary("tinyasr_jni")
                _engineAvailable.value = true
                _lastLoadError.value = null
                Log.i(TAG, "libtinyasr_jni.so loaded successfully")
                true
            } catch (ule: UnsatisfiedLinkError) {
                _engineAvailable.value = false
                val msg = ule.message ?: "UnsatisfiedLinkError loading libtinyasr_jni.so"
                _lastLoadError.value = msg
                CrashReporter.appendError(
                    context = context,
                    source = "TinyAsrEngine.loadLibrary",
                    message = "Ovozni tanish moduli yuklanmadi: $msg",
                    throwable = ule,
                )
                false
            } catch (t: Throwable) {
                _engineAvailable.value = false
                val msg = t.message ?: t.javaClass.simpleName
                _lastLoadError.value = msg
                CrashReporter.appendError(
                    context = context,
                    source = "TinyAsrEngine.loadLibrary",
                    message = "Ovozni tanish moduli yuklanmadi: $msg",
                    throwable = t,
                )
                false
            }
        }
    }

    suspend fun version(): Int? = withContext(nativeDispatcher) {
        if (!ensureNativeLoaded()) return@withContext null
        runCatching { nativeVersion() }.onFailure { err ->
            CrashReporter.appendError(
                context = context,
                source = "TinyAsrEngine.version",
                message = "tinyasr_version() failed",
                throwable = err,
            )
        }.getOrNull()
    }

    suspend fun loadModel(asrModelPath: String, vadModelPath: String): Boolean =
        withContext(nativeDispatcher) {
            if (!ensureNativeLoaded()) return@withContext false
            if (modelsHandle != 0L && loadedAsrPath == asrModelPath && loadedVadPath == vadModelPath) {
                return@withContext true
            }
            freeModelsOnNativeThread()

            val asrFile = File(asrModelPath)
            val vadFile = File(vadModelPath)
            if (!asrFile.exists() || asrFile.length() <= 0L) {
                val msg = "ASR model missing or empty: $asrModelPath"
                _lastLoadError.value = msg
                CrashReporter.appendError(context, "TinyAsrEngine.loadModel", msg)
                return@withContext false
            }
            if (!vadFile.exists() || vadFile.length() <= 0L) {
                val msg = "VAD model missing or empty: $vadModelPath"
                _lastLoadError.value = msg
                CrashReporter.appendError(context, "TinyAsrEngine.loadModel", msg)
                return@withContext false
            }

            return@withContext try {
                val asrBytes = asrFile.readBytes()
                val vadBytes = vadFile.readBytes()
                val threads = defaultThreadCount()
                val handle = nativeLoad(asrBytes, vadBytes, threads)
                if (handle == 0L) {
                    val msg = "nativeLoad returned 0 for $asrModelPath"
                    _lastLoadError.value = msg
                    CrashReporter.appendError(context, "TinyAsrEngine.loadModel", msg)
                    false
                } else {
                    modelsHandle = handle
                    loadedAsrPath = asrModelPath
                    loadedVadPath = vadModelPath
                    _lastLoadError.value = null
                    Log.i(TAG, "Loaded tinyasr models (handle=$handle, threads=$threads)")
                    true
                }
            } catch (t: Throwable) {
                val msg = t.message ?: t.javaClass.simpleName
                _lastLoadError.value = msg
                CrashReporter.appendError(
                    context = context,
                    source = "TinyAsrEngine.loadModel",
                    message = "Failed to load model from $asrModelPath",
                    throwable = t,
                )
                false
            }
        }

    suspend fun languageCount(): Int = withContext(nativeDispatcher) {
        if (!_engineAvailable.value || modelsHandle == 0L) return@withContext 0
        runCatching { nativeLanguageCount(modelsHandle) }.getOrDefault(0)
    }

    suspend fun languages(): List<String> = withContext(nativeDispatcher) {
        if (!_engineAvailable.value || modelsHandle == 0L) return@withContext emptyList()
        runCatching {
            val count = nativeLanguageCount(modelsHandle)
            (0 until count).mapNotNull { idx ->
                nativeLanguage(modelsHandle, idx).takeIf { it.isNotBlank() }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun start(
        languageCode: String,
        beam: Int = DEFAULT_BEAM,
        lowCpu: Boolean = false,
    ): Boolean = withContext(nativeDispatcher) {
        if (!_engineAvailable.value || modelsHandle == 0L) return@withContext false
        freeSessionOnNativeThread()
        committedWords.clear()
        latestPartialWords = emptyList()

        return@withContext try {
            val availableLanguages = (0 until nativeLanguageCount(modelsHandle)).mapNotNull { index ->
                nativeLanguage(modelsHandle, index).takeIf { it.isNotBlank() }
            }
            val selectedLanguage = resolveTinyAsrLanguage(languageCode, availableLanguages)
                ?: throw IllegalArgumentException(
                    "Language '$languageCode' is not supported by this model. Available: " + availableLanguages.joinToString(", "),
                )
            latestDetectedLanguage = selectedLanguage
            Log.i(TAG, "Starting tinyasr session with language=$selectedLanguage")

            val handle = nativeSessionNew(
                handle = modelsHandle,
                lang = selectedLanguage,
                beam = beam,
                lowCpu = lowCpu,
            )
            if (handle == 0L) {
                val msg = "nativeSessionNew returned 0"
                _lastLoadError.value = msg
                CrashReporter.appendError(context, "TinyAsrEngine.start", msg)
                false
            } else {
                sessionHandle = handle
                true
            }
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            _lastLoadError.value = msg
            CrashReporter.appendError(
                context = context,
                source = "TinyAsrEngine.start",
                message = "Failed to create recognition session",
                throwable = t,
            )
            false
        }
    }

    suspend fun push(pcm: FloatArray, count: Int = pcm.size): RecognitionResult? =
        withContext(nativeDispatcher) {
            if (!_engineAvailable.value || sessionHandle == 0L || count <= 0) return@withContext null
            val chunk = if (count == pcm.size) pcm else pcm.copyOf(count)
            try {
                val json = nativePush(sessionHandle, chunk)
                applyParsedBatch(json, isFinal = false)
            } catch (t: Throwable) {
                CrashReporter.appendError(
                    context = context,
                    source = "TinyAsrEngine.push",
                    message = "nativePush failed",
                    throwable = t,
                )
                null
            }
        }

    suspend fun finish(): RecognitionResult? = withContext(nativeDispatcher) {
        if (!_engineAvailable.value || sessionHandle == 0L) return@withContext null
        try {
            val json = nativeFinish(sessionHandle)
            val result = applyParsedBatch(json, isFinal = true)
            freeSessionOnNativeThread()
            result
        } catch (t: Throwable) {
            CrashReporter.appendError(
                context = context,
                source = "TinyAsrEngine.finish",
                message = "nativeFinish failed",
                throwable = t,
            )
            freeSessionOnNativeThread()
            null
        }
    }

    suspend fun release() = withContext(nativeDispatcher) {
        freeModelsOnNativeThread()
    }

    /**
     * Runs an end-to-end diagnostic check: inspects `nativeLibraryDir` for
     * `libtinyasr_jni.so`, checks bundled `assets/models/`, loads `libtinyasr_jni.so`,
     * extracts bundled models if missing, calls `nativeLoad`, and reports language count
     * + `tinyasr_version()`.
     */
    suspend fun runSelfTest(modelManager: ModelManager): EngineSelfTestReport {
        val nativeDir = context.applicationInfo.nativeLibraryDir.orEmpty()
        val soInApk = runCatching {
            ZipFile(context.applicationInfo.sourceDir).use { apk ->
                val entries = apk.entries()
                var found = false
                while (entries.hasMoreElements()) {
                    if (entries.nextElement().name.matches(Regex("lib/[^/]+/libtinyasr_jni\\.so"))) {
                        found = true
                        break
                    }
                }
                found
            }
        }.getOrDefault(false)
        val assetFiles = runCatching {
            context.assets.list("models")?.toSet().orEmpty()
        }.getOrDefault(emptySet())
        val uzAsset = "uz.tzf.gz" in assetFiles || "uz.tzf" in assetFiles
        val vadAsset = "silero_vad.onnx.gz" in assetFiles || "silero_vad.onnx" in assetFiles

        var uzReadInfo = "not loaded"
        var vadReadInfo = "not loaded"

        val libOk = ensureNativeLoaded()
        if (!libOk) {
            return EngineSelfTestReport(
                libraryLoaded = false,
                modelsLoaded = false,
                languageCount = 0,
                languages = emptyList(),
                tinyAsrVersion = null,
                soFileInApk = soInApk,
                nativeLibraryDir = nativeDir,
                uzAssetPresent = uzAsset,
                vadAssetPresent = vadAsset,
                uzAssetReadInfo = uzReadInfo,
                vadAssetReadInfo = vadReadInfo,
                errorMessage = _lastLoadError.value ?: "libtinyasr_jni.so not loaded",
            )
        }

        val ver = version()
        modelManager.ensureBundledModelsExtracted()
        uzReadInfo = modelManager.bundledAssetReadInfo("uz")
        vadReadInfo = modelManager.bundledAssetReadInfo("silero_vad")
        val asrFile = modelManager.modelFileByCode("uz")
        val vadFile = modelManager.vadFile()

        if (asrFile == null || vadFile == null) {
            val missing = buildList {
                if (asrFile == null) add("uz.tzf")
                if (vadFile == null) add("silero_vad.onnx")
            }.joinToString(", ")
            val msg = "Missing model file(s): $missing"
            CrashReporter.appendError(context, "TinyAsrEngine.selfTest", msg)
            return EngineSelfTestReport(
                libraryLoaded = true,
                modelsLoaded = false,
                languageCount = 0,
                languages = emptyList(),
                tinyAsrVersion = ver,
                soFileInApk = soInApk,
                nativeLibraryDir = nativeDir,
                uzAssetPresent = uzAsset,
                vadAssetPresent = vadAsset,
                uzAssetReadInfo = uzReadInfo,
                vadAssetReadInfo = vadReadInfo,
                errorMessage = msg,
            )
        }

        val loaded = loadModel(asrFile.absolutePath, vadFile.absolutePath)
        if (!loaded) {
            return EngineSelfTestReport(
                libraryLoaded = true,
                modelsLoaded = false,
                languageCount = 0,
                languages = emptyList(),
                tinyAsrVersion = ver,
                soFileInApk = soInApk,
                nativeLibraryDir = nativeDir,
                uzAssetPresent = uzAsset,
                vadAssetPresent = vadAsset,
                uzAssetReadInfo = uzReadInfo,
                vadAssetReadInfo = vadReadInfo,
                errorMessage = _lastLoadError.value ?: "nativeLoad failed",
            )
        }

        val langList = languages()
        val count = languageCount()
        return EngineSelfTestReport(
            libraryLoaded = true,
            modelsLoaded = true,
            languageCount = count,
            languages = langList,
            tinyAsrVersion = ver,
            soFileInApk = soInApk,
            nativeLibraryDir = nativeDir,
            uzAssetPresent = uzAsset,
            vadAssetPresent = vadAsset,
            uzAssetReadInfo = uzReadInfo,
            vadAssetReadInfo = vadReadInfo,
            errorMessage = null,
        )
    }

    private fun applyParsedBatch(json: String, isFinal: Boolean): RecognitionResult? {
        val batch = TinyAsrResultParser.parseEvents(json)
        batch.detectedLanguage?.let { latestDetectedLanguage = it }

        if (batch.replacedWords != null) {
            committedWords.clear()
            committedWords.addAll(batch.replacedWords)
            latestPartialWords = emptyList()
        } else {
            if (batch.committedWords.isNotEmpty()) {
                committedWords.addAll(batch.committedWords)
            }
            if (batch.partialWords != null) {
                latestPartialWords = batch.partialWords
            } else if (batch.committedWords.isNotEmpty() || isFinal) {
                latestPartialWords = emptyList()
            }
        }

        if (!isFinal && !batch.hasText) {
            return null
        }

        val combinedWords = if (isFinal) {
            committedWords.toList()
        } else {
            committedWords + latestPartialWords
        }
        val text = TinyAsrResultParser.joinWords(combinedWords)
        if (text.isBlank()) {
            return null
        }

        return RecognitionResult(
            text = text,
            isFinal = isFinal,
            speechDetected = true,
            vadProbability = batch.eouProbability ?: 0f,
            language = latestDetectedLanguage,
            endOfUtterance = batch.endOfUtterance,
            words = combinedWords,
        )
    }

    private fun freeSessionOnNativeThread() {
        if (sessionHandle != 0L && _engineAvailable.value) {
            runCatching { nativeSessionFree(sessionHandle) }
        }
        sessionHandle = 0L
    }

    private fun freeModelsOnNativeThread() {
        freeSessionOnNativeThread()
        if (modelsHandle != 0L && _engineAvailable.value) {
            runCatching { nativeFree(modelsHandle) }
        }
        modelsHandle = 0L
        loadedAsrPath = null
        loadedVadPath = null
    }

    private fun defaultThreadCount(): Int =
        Runtime.getRuntime().availableProcessors().coerceIn(1, 2)

    // --- JNI declarations mapped to app/src/main/cpp/tinyasr_jni.c ---
    private external fun nativeVersion(): Int
    private external fun nativeLoad(asr: ByteArray, vad: ByteArray, threads: Int): Long
    private external fun nativeFree(handle: Long)
    private external fun nativeLanguageCount(handle: Long): Int
    private external fun nativeLanguage(handle: Long, index: Int): String
    private external fun nativeSessionNew(
        handle: Long,
        lang: String,
        beam: Int,
        lowCpu: Boolean,
    ): Long
    private external fun nativePush(session: Long, pcm: FloatArray): String
    private external fun nativeFinish(session: Long): String
    private external fun nativeSessionFree(session: Long)

    companion object {
        private const val TAG = "TinyAsrEngine"
        private const val DEFAULT_BEAM = 4
    }
}
