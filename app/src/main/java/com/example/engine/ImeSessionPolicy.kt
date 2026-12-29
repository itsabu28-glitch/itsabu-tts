package com.example.engine

/** True only for a voice-IME session; existing in-app and bubble sessions are not discardable here. */
internal fun shouldDiscardImeResult(activeSource: String, requestedSource: String): Boolean =
    activeSource == "ime" && requestedSource == "ime"
