package com.example.data.models

import android.content.Context
import com.example.util.CrashReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

enum class ModelErrorKind {
    NETWORK,
    HTTP,
    SIZE_MISMATCH,
    CHECKSUM_MISMATCH,
    EXTRACT_FAILED,
}

sealed interface ModelInstallState {
    data object NotDownloaded : ModelInstallState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : ModelInstallState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data object Verifying : ModelInstallState
    data object Extracting : ModelInstallState
    data class Ready(val extractedSizeBytes: Long) : ModelInstallState
    data class Error(
        val kind: ModelErrorKind,
        val httpCode: Int? = null,
        val failedUrl: String = "",
        val detail: String = "",
    ) : ModelInstallState
}

/**
 * Pure, unit-testable state tracker for model downloads, extraction, and storage totals.
 */
class ModelStateStore(
    val models: List<LanguageModelInfo> = TinyAsrCatalog.allModels,
) {
    private val _states = MutableStateFlow<Map<String, ModelInstallState>>(
        models.associate { it.code to ModelInstallState.NotDownloaded },
    )
    val states: StateFlow<Map<String, ModelInstallState>> = _states.asStateFlow()

    fun setState(code: String, state: ModelInstallState) {
        _states.update { current -> current + (code to state) }
    }

    fun getState(code: String): ModelInstallState =
        _states.value[code] ?: ModelInstallState.NotDownloaded

    fun totalUsedBytes(): Long =
        _states.value.values.sumOf { state ->
            when (state) {
                is ModelInstallState.Ready -> state.extractedSizeBytes
                else -> 0L
            }
        }

    fun readyCount(): Int =
        _states.value.values.count { it is ModelInstallState.Ready }

    fun hasAnyReadyModel(): Boolean = readyCount() > 0

    fun isModelReady(code: String): Boolean {
        val resolved = TinyAsrCatalog.findByCode(code)?.code ?: code
        return _states.value[resolved] is ModelInstallState.Ready
    }

    fun markReadyIfPresent(sizesByCode: Map<String, Long>) {
        _states.update { current ->
            current.mapValues { (code, existing) ->
                val diskSize = sizesByCode[code]
                when {
                    diskSize != null && diskSize > 0L -> ModelInstallState.Ready(diskSize)
                    existing is ModelInstallState.Ready -> ModelInstallState.NotDownloaded
                    else -> existing
                }
            }
        }
    }
}

/**
 * Downloads gzipped `.tzf.gz` models from HuggingFace (`TelegramMessenger/TinyASR/models/`),
 * follows CDN redirects, supports HTTP Range resume & retries, verifies size/optional SHA-256,
 * extracts the `.tzf` file via [GZIPInputStream], and deletes the compressed `.gz` archive.
 */
class ModelManager(
    private val context: Context,
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    val modelsDir: File = File(context.applicationContext.filesDir, "models").apply { mkdirs() }
    val store: ModelStateStore = ModelStateStore(TinyAsrCatalog.allModels)
    val states: StateFlow<Map<String, ModelInstallState>> = store.states

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val bundledAssetReadInfo = ConcurrentHashMap<String, String>()

    fun bundledAssetReadInfo(modelCode: String): String =
        bundledAssetReadInfo[modelCode] ?: "not recorded"

    init {
        refreshFromDisk()
    }

    fun refreshFromDisk() {
        val sizes = mutableMapOf<String, Long>()
        for (model in TinyAsrCatalog.allModels) {
            val extracted = extractedModelFile(model)
            if (extracted.exists() && extracted.length() > 0L) {
                sizes[model.code] = extracted.length()
            }
        }
        store.markReadyIfPresent(sizes)
    }

    fun compressedModelFile(model: LanguageModelInfo): File = File(modelsDir, model.fileName)

    fun extractedModelFile(model: LanguageModelInfo): File = File(modelsDir, model.extractedFileName)

    fun modelFileByCode(code: String): File? {
        val info = TinyAsrCatalog.findByCode(code) ?: return null
        val file = extractedModelFile(info)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun vadFile(): File? {
        val file = File(modelsDir, LanguageModelInfo.SILERO_VAD_FILE.removeSuffix(".gz"))
        return if (file.exists() && file.length() > 0L) file else null
    }

    /**
     * Decompresses bundled `assets/models/uz.tzf.gz` and `assets/models/silero_vad.onnx.gz`
     * into app-private storage on first use. Already-extracted non-empty files are cached
     * and never decompressed again.
     */
    suspend fun ensureBundledModelsExtracted(): Boolean = withContext(Dispatchers.IO) {
        val asrOk = extractAssetIfMissing(
            rawAssetPath = "models/uz.tzf",
            compressedAssetPath = "models/uz.tzf.gz",
            targetFile = File(modelsDir, "uz.tzf"),
            modelCode = "uz",
        )
        val vadOk = extractAssetIfMissing(
            rawAssetPath = "models/silero_vad.onnx",
            compressedAssetPath = "models/${LanguageModelInfo.SILERO_VAD_FILE}",
            targetFile = File(modelsDir, LanguageModelInfo.SILERO_VAD_FILE.removeSuffix(".gz")),
            modelCode = "silero_vad",
        )
        refreshFromDisk()
        asrOk && vadOk
    }

    private fun extractAssetIfMissing(
        rawAssetPath: String,
        compressedAssetPath: String,
        targetFile: File,
        modelCode: String,
    ): Boolean {
        if (targetFile.exists() && targetFile.length() > 0L) {
            val rawExists = runCatching { context.assets.open(rawAssetPath).use { } }.isSuccess
            val usedAsset = if (rawExists) rawAssetPath else compressedAssetPath
            val readMode = if (rawExists) "raw (cached)" else "gunzipped (cached)"
            val info = "$usedAsset (${targetFile.length()} bytes, $readMode)"
            bundledAssetReadInfo[modelCode] = info
            CrashReporter.appendError(
                context = context,
                source = "ModelManager.assetRead",
                message = "$modelCode model: $info",
            )
            return true
        }
        val tmpFile = File(modelsDir, "${targetFile.name}.asset.tmp")
        return try {
            var usedAsset = rawAssetPath
            var readMode = "raw"
            val rawInput = try {
                context.assets.open(rawAssetPath)
            } catch (_: java.io.FileNotFoundException) {
                usedAsset = compressedAssetPath
                readMode = "gunzipped"
                context.assets.open(compressedAssetPath)
            }

            rawInput.use { assetIn ->
                val input = if (readMode == "gunzipped") GZIPInputStream(assetIn) else assetIn
                input.use { modelIn ->
                    FileOutputStream(tmpFile).use { out ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = modelIn.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
            }
            if (tmpFile.length() <= 0L) {
                tmpFile.delete()
                return false
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            val info = "$usedAsset (${targetFile.length()} bytes, $readMode)"
            bundledAssetReadInfo[modelCode] = info
            CrashReporter.appendError(
                context = context,
                source = "ModelManager.assetRead",
                message = "$modelCode model: $info",
            )
            true
        } catch (ex: Throwable) {
            if (tmpFile.exists()) tmpFile.delete()
            // Missing asset is expected in cloud preview builds without bundled models.
            if (ex !is java.io.FileNotFoundException) {
                CrashReporter.appendError(
                    context = context,
                    source = "ModelManager.extractAsset",
                    message = "Failed to extract bundled asset $rawAssetPath or $compressedAssetPath",
                    throwable = ex,
                )
            }
            false
        }
    }

    suspend fun downloadModel(model: LanguageModelInfo) = coroutineScope {
        // Cancel any stale/finished job entry before retrying without restarting the app.
        activeJobs[model.code]?.let { existing ->
            if (existing.isActive) return@coroutineScope
            activeJobs.remove(model.code)
        }

        val url = model.downloadUrl
        val job = launch(Dispatchers.IO) {
            val gzFile = compressedModelFile(model)
            val partFile = File(modelsDir, "${model.fileName}.part")
            val extractedFile = extractedModelFile(model)
            val extractTmpFile = File(modelsDir, "${model.extractedFileName}.tmp")

            var attempt = 0
            val maxAttempts = 3
            var lastError: ModelInstallState.Error? = null

            while (attempt < maxAttempts) {
                attempt += 1
                try {
                    val existingBytes = if (partFile.exists()) partFile.length() else 0L
                    store.setState(
                        model.code,
                        ModelInstallState.Downloading(existingBytes, model.expectedSizeBytes),
                    )

                    val reqBuilder = Request.Builder()
                        .url(url)
                        .header("User-Agent", "itsabu-TTS-Android/1.0")
                        .header("Accept", "*/*")
                    if (existingBytes > 0L) {
                        reqBuilder.header("Range", "bytes=$existingBytes-")
                    }

                    var shouldRetryHttp = false
                    httpClient.newCall(reqBuilder.build()).execute().use { response ->
                        when {
                            response.code == 416 -> {
                                // Partial file already matches or exceeds remote length.
                            }
                            !response.isSuccessful -> {
                                val err = ModelInstallState.Error(
                                    kind = ModelErrorKind.HTTP,
                                    httpCode = response.code,
                                    failedUrl = url,
                                    detail = response.message,
                                )
                                lastError = err
                                CrashReporter.appendError(
                                    context = context,
                                    source = "ModelManager.downloadModel",
                                    message = "HTTP ${response.code} for $url (${response.message})",
                                )
                                if (response.code == 429 || response.code >= 500) {
                                    shouldRetryHttp = true
                                } else {
                                    // Clear any corrupt partial file on client 4xx errors.
                                    if (partFile.exists()) partFile.delete()
                                }
                            }
                            else -> {
                                val isResume = response.code == 206 && existingBytes > 0L
                                val body = response.body ?: throw IOException("Empty response body")
                                val contentLen = body.contentLength()
                                val totalBytes = when {
                                    isResume && contentLen > 0L -> existingBytes + contentLen
                                    contentLen > 0L -> contentLen
                                    else -> model.expectedSizeBytes
                                }
                                var downloaded = if (isResume) existingBytes else 0L
                                FileOutputStream(partFile, isResume).use { fos ->
                                    body.byteStream().use { input ->
                                        val buffer = ByteArray(32 * 1024)
                                        var lastEmit = 0L
                                        while (true) {
                                            val read = input.read(buffer)
                                            if (read == -1) break
                                            fos.write(buffer, 0, read)
                                            downloaded += read
                                            val now = System.currentTimeMillis()
                                            if (now - lastEmit >= 120L || downloaded == totalBytes) {
                                                lastEmit = now
                                                store.setState(
                                                    model.code,
                                                    ModelInstallState.Downloading(downloaded, totalBytes),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val httpErr = lastError
                    if (httpErr != null && httpErr.kind == ModelErrorKind.HTTP) {
                        if (shouldRetryHttp && attempt < maxAttempts) {
                            delay(800L * attempt)
                            lastError = null
                            continue
                        }
                        store.setState(model.code, httpErr)
                        return@launch
                    }

                    store.setState(model.code, ModelInstallState.Verifying)

                    val actualSize = partFile.length()
                    if (actualSize <= 0L) {
                        val sizeErr = ModelInstallState.Error(
                            kind = ModelErrorKind.SIZE_MISMATCH,
                            failedUrl = url,
                            detail = "Downloaded 0 bytes",
                        )
                        lastError = sizeErr
                        partFile.delete()
                        if (attempt < maxAttempts) {
                            delay(800L * attempt)
                            continue
                        }
                        store.setState(model.code, sizeErr)
                        return@launch
                    }

                    if (model.sha256.isNotBlank()) {
                        val digest = sha256Hex(partFile)
                        if (!digest.equals(model.sha256, ignoreCase = true)) {
                            partFile.delete()
                            store.setState(
                                model.code,
                                ModelInstallState.Error(
                                    kind = ModelErrorKind.CHECKSUM_MISMATCH,
                                    failedUrl = url,
                                    detail = digest.take(12),
                                ),
                            )
                            return@launch
                        }
                    }

                    // Move .part -> .gz
                    if (gzFile.exists()) gzFile.delete()
                    if (!partFile.renameTo(gzFile)) {
                        partFile.copyTo(gzFile, overwrite = true)
                        partFile.delete()
                    }

                    // Extract gzipped .tzf.gz -> .tzf and delete .gz archive
                    store.setState(model.code, ModelInstallState.Extracting)
                    try {
                        if (extractTmpFile.exists()) extractTmpFile.delete()
                        GZIPInputStream(FileInputStream(gzFile)).use { gzipIn ->
                            FileOutputStream(extractTmpFile).use { out ->
                                val buf = ByteArray(32 * 1024)
                                while (true) {
                                    val read = gzipIn.read(buf)
                                    if (read == -1) break
                                    out.write(buf, 0, read)
                                }
                            }
                        }
                        if (extractTmpFile.length() <= 0L) {
                            throw IOException("Extracted file is empty")
                        }
                        if (extractedFile.exists()) extractedFile.delete()
                        if (!extractTmpFile.renameTo(extractedFile)) {
                            extractTmpFile.copyTo(extractedFile, overwrite = true)
                            extractTmpFile.delete()
                        }
                        // Delete compressed .gz archive after successful extraction
                        if (gzFile.exists()) gzFile.delete()
                        store.setState(
                            model.code,
                            ModelInstallState.Ready(extractedSizeBytes = extractedFile.length()),
                        )
                        return@launch
                    } catch (ex: IOException) {
                        extractTmpFile.delete()
                        gzFile.delete()
                        CrashReporter.appendError(
                            context = context,
                            source = "ModelManager.extractGzip",
                            message = "Failed extracting ${model.fileName}",
                            throwable = ex,
                        )
                        store.setState(
                            model.code,
                            ModelInstallState.Error(
                                kind = ModelErrorKind.EXTRACT_FAILED,
                                failedUrl = url,
                                detail = ex.localizedMessage.orEmpty(),
                            ),
                        )
                        return@launch
                    }
                } catch (ce: CancellationException) {
                    // Keep .part file so the user can resume via HTTP Range.
                    store.setState(model.code, ModelInstallState.NotDownloaded)
                    throw ce
                } catch (ioe: IOException) {
                    val netErr = ModelInstallState.Error(
                        kind = ModelErrorKind.NETWORK,
                        failedUrl = url,
                        detail = ioe.localizedMessage.orEmpty(),
                    )
                    lastError = netErr
                    if (attempt < maxAttempts) {
                        delay(800L * attempt)
                    } else {
                        CrashReporter.appendError(
                            context = context,
                            source = "ModelManager.downloadModel",
                            message = "Network error for $url",
                            throwable = ioe,
                        )
                        store.setState(model.code, netErr)
                        return@launch
                    }
                }
            }

            lastError?.let { store.setState(model.code, it) }
        }

        activeJobs[model.code] = job
        try {
            job.join()
        } finally {
            activeJobs.remove(model.code, job)
        }
    }

    fun cancelDownload(code: String) {
        activeJobs.remove(code)?.cancel()
    }

    suspend fun deleteModel(model: LanguageModelInfo): Boolean = withContext(Dispatchers.IO) {
        cancelDownload(model.code)
        val extracted = extractedModelFile(model)
        val gz = compressedModelFile(model)
        val part = File(modelsDir, "${model.fileName}.part")
        val tmp = File(modelsDir, "${model.extractedFileName}.tmp")
        if (part.exists()) part.delete()
        if (gz.exists()) gz.delete()
        if (tmp.exists()) tmp.delete()
        val deleted = if (extracted.exists()) extracted.delete() else true
        store.setState(model.code, ModelInstallState.NotDownloaded)
        deleted
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 100.0) String.format("%.0f MB", mb) else String.format("%.1f MB", mb)
        }

        private fun sha256Hex(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    md.update(buffer, 0, read)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        private fun defaultHttpClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(25, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
    }
}
