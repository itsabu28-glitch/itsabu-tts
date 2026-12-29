package com.example

import com.example.engine.shouldDiscardImeResult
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
}
