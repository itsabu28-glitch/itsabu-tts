package com.example.engine

/** True only for a voice-IME session; existing in-app and bubble sessions are not discardable here. */
internal fun shouldDiscardImeResult(activeSource: String, requestedSource: String): Boolean =
    activeSource == "ime" && requestedSource == "ime"

/** Wait for the previous IME recording job to finish before opening another AudioRecord. */
internal suspend fun awaitImeDiscardBeforeRestart(discardJob: kotlinx.coroutines.Job?) {
    discardJob?.join()
}

/** Cancel a queued IME restart as soon as the IME panel closes. */
internal fun cancelImeRestartBeforeDiscard(restartJob: kotlinx.coroutines.Job?): kotlinx.coroutines.Job? {
    restartJob?.cancel()
    return null
}

/** Holds one final callback and clears it atomically from the caller's perspective before invocation. */
internal class CallbackSlot<T> {
    private var value: T? = null

    fun set(callback: T?) {
        value = callback
    }

    fun clear() {
        value = null
    }

    fun take(): T? {
        val callback = value
        value = null
        return callback
    }
}

/** The voice keyboard always uses a fixed 10-second pause, without changing app/bubble timing. */
internal fun silenceTimeoutForSource(source: String, configuredTimeoutMs: Long): Long =
    if (source == "ime") 10_000L else configuredTimeoutMs

/** Only the IME ends a recording after ten seconds even when no speech was detected. */
internal fun stopAfterSilenceWithoutSpeech(source: String): Boolean = source == "ime"
