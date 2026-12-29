package com.example

import com.example.engine.CallbackSlot
import com.example.engine.awaitImeDiscardBeforeRestart
import com.example.engine.cancelImeRestartBeforeDiscard
import com.example.engine.shouldDiscardImeResult
import com.example.engine.silenceTimeoutForSource
import com.example.engine.stopAfterSilenceWithoutSpeech
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeSessionPolicyTest {
    @Test fun imeSessionCanBeDiscarded() {
        assertTrue(shouldDiscardImeResult("ime", "ime"))
    }

    @Test fun inAppSessionIsNeverDiscardedByImeClose() {
        assertFalse(shouldDiscardImeResult("in_app", "ime"))
    }

    @Test fun bubbleSessionIsNeverDiscardedByImeClose() {
        assertFalse(shouldDiscardImeResult("bubble", "ime"))
    }

    @Test fun imeCloseCannotDiscardOtherSource() {
        assertFalse(shouldDiscardImeResult("ime", "in_app"))
    }

    @Test fun immediateImeRestartWaitsForDiscardToFinish() = runBlocking {
        val discardFinished = CompletableDeferred<Unit>()
        val discardJob = launch { discardFinished.await() }
        var restartStarted = false

        val restartJob = launch(start = CoroutineStart.UNDISPATCHED) {
            awaitImeDiscardBeforeRestart(discardJob)
            restartStarted = true
        }

        assertFalse(restartStarted)
        discardFinished.complete(Unit)
        restartJob.join()
        assertTrue(restartStarted)
    }

    @Test fun discardRestartQueuedThenClosedAgainDoesNotStart() = runBlocking {
        val discardFinished = CompletableDeferred<Unit>()
        val discardJob = launch { discardFinished.await() }
        var restartStarted = false

        var queuedRestart: Job? = launch(start = CoroutineStart.UNDISPATCHED) {
            awaitImeDiscardBeforeRestart(discardJob)
            restartStarted = true
        }

        queuedRestart = cancelImeRestartBeforeDiscard(queuedRestart)
        discardFinished.complete(Unit)
        discardJob.join()
        queuedRestart?.join()

        assertFalse(restartStarted)
        assertNull(queuedRestart)
    }

    @Test fun imeUsesTenSecondSilenceTimeoutOnlyForIme() {
        assertEquals(10_000L, silenceTimeoutForSource("ime", 2_000L))
        assertEquals(2_000L, silenceTimeoutForSource("in_app", 2_000L))
        assertEquals(2_000L, silenceTimeoutForSource("bubble", 2_000L))
        assertTrue(stopAfterSilenceWithoutSpeech("ime"))
        assertFalse(stopAfterSilenceWithoutSpeech("in_app"))
        assertFalse(stopAfterSilenceWithoutSpeech("bubble"))
    }

    @Test fun takingCallbackBeforeInvokingPreservesNextSessionCallback() {
        val slot = CallbackSlot<(String) -> Unit>()
        var firstCalled = false
        var nextCalled = false
        val next: (String) -> Unit = { nextCalled = true }

        slot.set {
            firstCalled = true
            slot.set(next)
        }
        val callback = slot.take()
        callback?.invoke("first")

        assertTrue(firstCalled)
        assertNotNull(slot.take())
        assertFalse(nextCalled)
    }
}
