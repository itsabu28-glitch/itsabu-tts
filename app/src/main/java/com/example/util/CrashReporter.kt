package com.example.util

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Installs a global uncaught exception handler that writes detailed diagnostics
 * to `crash_log.txt` in app-private storage, logs non-fatal native/permission errors,
 * and inspects which ABIs are actually packaged inside the running APK.
 */
object CrashReporter {
    private const val TAG = "ItsabuCrashReporter"
    const val LOG_FILE_NAME = "crash_log.txt"

    @Volatile
    private var installed = false

    fun logFile(context: Context): File = File(context.applicationContext.filesDir, LOG_FILE_NAME)

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()

        if (BuildConfig.VERBOSE_CRASH_LOGS) {
            val abis = getPackagedApkAbis(appContext)
            Log.i(TAG, "Packaged APK ABIs: ${if (abis.isEmpty()) "none" else abis.joinToString(", ")}")
            Log.i(TAG, "Device supported ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
        }

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeCrashLog(
                    context = appContext,
                    header = "UNCAUGHT EXCEPTION (Thread: ${thread.name})",
                    throwable = throwable,
                    append = false,
                )
            } catch (ioError: Throwable) {
                Log.e(TAG, "Failed writing crash_log.txt", ioError)
            } finally {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun hasLog(context: Context): Boolean {
        val file = logFile(context)
        return file.exists() && file.length() > 0L
    }

    fun readLog(context: Context): String {
        val file = logFile(context)
        if (!file.exists()) return ""
        return runCatching { file.readText() }.getOrDefault("")
    }

    fun clearLog(context: Context): Boolean {
        val file = logFile(context)
        return runCatching {
            if (file.exists()) file.delete() else true
        }.getOrDefault(false)
    }

    fun appendError(
        context: Context,
        source: String,
        message: String,
        throwable: Throwable? = null,
    ) {
        if (BuildConfig.VERBOSE_CRASH_LOGS) {
            Log.e(TAG, "[$source] $message", throwable)
        }
        runCatching {
            writeCrashLog(
                context = context.applicationContext,
                header = "ERROR ($source): $message",
                throwable = throwable,
                append = true,
            )
        }
    }

    /**
     * Reads the running APK zip file and returns the sorted list of ABI directories
     * under `lib/<abi>/` that actually contain `.so` native libraries.
     */
    fun getPackagedApkAbis(context: Context): List<String> {
        val sourceDir = context.applicationInfo.sourceDir ?: return emptyList()
        return runCatching {
            val abis = linkedSetOf<String>()
            ZipFile(sourceDir).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.startsWith("lib/") && name.endsWith(".so")) {
                        val parts = name.split('/')
                        if (parts.size >= 3 && parts[1].isNotBlank()) {
                            abis.add(parts[1])
                        }
                    }
                }
            }
            abis.sorted()
        }.getOrDefault(emptyList())
    }

    fun getNativeSoFiles(context: Context): List<String> {
        val sourceDir = context.applicationInfo.sourceDir ?: return emptyList()
        return runCatching {
            val files = mutableListOf<String>()
            ZipFile(sourceDir).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.startsWith("lib/") && name.endsWith(".so")) {
                        files.add(name)
                    }
                }
            }
            files.sorted()
        }.getOrDefault(emptyList())
    }

    fun deviceSummary(context: Context): String {
        val apkAbis = getPackagedApkAbis(context)
        val apkAbisText = if (apkAbis.isEmpty()) "(none packaged)" else apkAbis.joinToString(", ")
        return buildString {
            appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Build type: ${BuildConfig.BUILD_TYPE} (verbose=${BuildConfig.VERBOSE_CRASH_LOGS})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android API: ${Build.VERSION.SDK_INT} (Android ${Build.VERSION.RELEASE})")
            appendLine("Device ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
            appendLine("APK packaged ABIs: $apkAbisText")
        }
    }

    private fun writeCrashLog(
        context: Context,
        header: String,
        throwable: Throwable?,
        append: Boolean,
    ) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
        val content = buildString {
            if (append) {
                appendLine()
                appendLine("------------------------------------------------------------")
            }
            appendLine("=== $header ===")
            appendLine("Time: $timestamp")
            append(deviceSummary(context))
            if (throwable != null) {
                appendLine("Exception class: ${throwable.javaClass.name}")
                appendLine("Message: ${throwable.message ?: "(no message)"}")
                appendLine()
                appendLine("Stack trace:")
                val sw = StringWriter()
                PrintWriter(sw).use { pw ->
                    throwable.printStackTrace(pw)
                    if (BuildConfig.VERBOSE_CRASH_LOGS) {
                        var cause = throwable.cause
                        var depth = 0
                        while (cause != null && depth < 5) {
                            pw.println("Caused by [depth $depth]: ${cause.javaClass.name}: ${cause.message}")
                            cause = cause.cause
                            depth += 1
                        }
                    }
                }
                appendLine(sw.toString().trimEnd())
            }
        }

        val file = logFile(context)
        if (append && file.exists()) {
            file.appendText(content)
        } else {
            file.writeText(content)
        }
    }
}
