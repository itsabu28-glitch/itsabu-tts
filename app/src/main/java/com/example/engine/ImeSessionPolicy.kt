package com.example.engine

/** True only for a voice-IME session; existing in-app and bubble sessions are not discardable here. */
internal fun shouldDiscardImeResult(activeSource: String, requestedSource: String): Boolean =
    activeSource == "ime" && requestedSource == "ime"


/** Wait for an IME discard to finish before allowing a replacement session to start. */
internal suspend fun awaitImeDiscardBeforeRestart(discardJob: kotlinx.coroutines.Job?) {
    discardJob?.join()
}


/** Cancel a queued IME restart as soon as the IME panel closes. */
internal fun cancelImeRestartBeforeDiscard(restartJob: kotlinx.coroutines.Job?): kotlinx.coroutines.Job? {
    restartJob?.cancel()
    return null
}
