package com.example

import com.example.engine.TinyAsrResultParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TinyAsrResultParserTest {

    @Test
    fun parseEvents_handlesCommitWordsWithTimestamps() {
        val json = """
            [
              {
                "type": "commit",
                "words": [
                  {"text": "Salom,", "start": 0.12, "end": 0.55},
                  {"text": "dunyo!", "start": 0.60, "end": 1.05}
                ]
              }
            ]
        """.trimIndent()

        val batch = TinyAsrResultParser.parseEvents(json)
        assertTrue(batch.hasText)
        assertEquals(2, batch.committedWords.size)
        assertEquals("Salom,", batch.committedWords[0].word)
        assertEquals(0.12f, batch.committedWords[0].startSec, 0.001f)
        assertEquals(1.05f, batch.committedWords[1].endSec, 0.001f)
        assertEquals("Salom, dunyo!", TinyAsrResultParser.joinWords(batch.committedWords))
        assertNull(batch.replacedWords)
        assertNull(batch.partialWords)
    }

    @Test
    fun parseEvents_handlesPartialOpenAndTail() {
        val json = """
            [
              {
                "type": "partial",
                "open": [{"text": "men", "start": 0.2, "end": 0.4}],
                "tail": [{"text": "kelayapman", "start": 0.41, "end": 0.9}]
              }
            ]
        """.trimIndent()

        val batch = TinyAsrResultParser.parseEvents(json)
        assertTrue(batch.hasText)
        assertNotNull(batch.partialWords)
        assertEquals(2, batch.partialWords?.size)
        assertEquals("men kelayapman", TinyAsrResultParser.joinWords(batch.partialWords.orEmpty()))
    }

    @Test
    fun parseEvents_handlesReplaceAndLanguageEvents() {
        val json = """
            [
              {"type": "language", "lang": "uz"},
              {"type": "commit", "words": [{"text": "old"}]},
              {
                "type": "replace",
                "words": [
                  {"text": "Salom", "start": 0.1, "end": 0.4},
                  {"text": "O'zbekiston!", "start": 0.5, "end": 1.2}
                ]
              }
            ]
        """.trimIndent()

        val batch = TinyAsrResultParser.parseEvents(json)
        assertEquals("uz", batch.detectedLanguage)
        assertTrue(batch.committedWords.isEmpty())
        assertEquals("Salom O'zbekiston!", TinyAsrResultParser.joinWords(batch.replacedWords.orEmpty()))
    }

    @Test
    fun parseEvents_ignoresEouOnlyAndEmptyEvents() {
        val eouOnly = """[{"type": "eou", "at": 3.1, "p": 0.93}]"""
        val parsed = TinyAsrResultParser.parseEvents(eouOnly)
        assertFalse(parsed.hasText)
        assertTrue(parsed.endOfUtterance)
        assertEquals(0.93f, parsed.eouProbability ?: 0f, 0.001f)

        assertFalse(TinyAsrResultParser.parseEvents("").hasText)
        assertFalse(TinyAsrResultParser.parseEvents("[]").hasText)
        assertFalse(TinyAsrResultParser.parseEvents("not valid json").hasText)
    }

    @Test
    fun parseEvents_handlesBlankWordsAndStringFallback() {
        val json = """
            [
              {"type": "partial", "open": [{"text": "   "}], "tail": ["tayyor"]}
            ]
        """.trimIndent()

        val batch = TinyAsrResultParser.parseEvents(json)
        assertTrue(batch.hasText)
        assertEquals("tayyor", TinyAsrResultParser.joinWords(batch.partialWords.orEmpty()))
    }
}
