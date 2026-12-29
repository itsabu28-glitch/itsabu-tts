package com.example

import com.example.engine.awaitImeDiscardBeforeRestart
import com.example.engine.cancelImeRestartBeforeDiscard
import com.example.engine.shouldDiscardImeResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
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

        var queuedRestart: kotlinx.coroutines.Job? = launch(start = CoroutineStart.UNDISPATCHED) {
            awaitImeDiscardBeforeRestart(discardJob)
            restartStarted = true
        }

        queuedRestart = cancelImeRestartBeforeDiscard(queuedRestart)
        discardFinished.complete(Unit)
        discardJob.join()
        queuedRestart?.join()

        assertFalse(restartStarted)
        assertTrue(queuedRestart == null)
    }
}
