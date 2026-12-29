package com.example.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * Parsed events produced by `tinyasr_session_push` and `tinyasr_session_finish`.
 *
 * JSON event schema from `dkaraush/tinyasr` (`include/tinyasr.h`):
 * - `{"type":"commit","words":[{"text":"Hello,","start":0.52,"end":0.9}, ...]}`
 * - `{"type":"replace","words":[...]}`
 * - `{"type":"partial","open":[...],"tail":[...]}`
 * - `{"type":"language","lang":"uz"}`
 * - `{"type":"eou","at":3.1,"p":0.93}`
 */
data class ParsedTinyAsrBatch(
    val committedWords: List<WordTimestamp> = emptyList(),
    val replacedWords: List<WordTimestamp>? = null,
    val partialWords: List<WordTimestamp>? = null,
    val detectedLanguage: String? = null,
    val endOfUtterance: Boolean = false,
    val eouProbability: Float? = null,
) {
    val hasText: Boolean
        get() = committedWords.isNotEmpty() ||
            (replacedWords != null && replacedWords.isNotEmpty()) ||
            (partialWords != null && partialWords.isNotEmpty())
}

object TinyAsrResultParser {

    fun parseEvents(jsonString: String): ParsedTinyAsrBatch {
        val trimmed = jsonString.trim()
        if (trimmed.isEmpty() || trimmed == "[]") {
            return ParsedTinyAsrBatch()
        }

        val array = runCatching { JSONArray(trimmed) }.getOrNull() ?: return ParsedTinyAsrBatch()
        val commits = mutableListOf<WordTimestamp>()
        var replaced: List<WordTimestamp>? = null
        var partial: List<WordTimestamp>? = null
        var detectedLang: String? = null
        var sawEou = false
        var eouProb: Float? = null

        for (i in 0 until array.length()) {
            val event = array.optJSONObject(i) ?: continue
            when (event.optString("type")) {
                "commit" -> {
                    val words = parseWordsArray(event.optJSONArray("words"))
                    if (words.isNotEmpty()) {
                        commits.addAll(words)
                    }
                }
                "replace" -> {
                    val words = parseWordsArray(event.optJSONArray("words"))
                    replaced = words
                    // A replace event supersedes earlier commits in the same batch.
                    commits.clear()
                }
                "partial" -> {
                    val openWords = parseWordsArray(event.optJSONArray("open"))
                    val tailWords = parseWordsArray(event.optJSONArray("tail"))
                    val fallbackWords = if (openWords.isEmpty() && tailWords.isEmpty()) {
                        parseWordsArray(event.optJSONArray("words"))
                    } else {
                        emptyList()
                    }
                    val combined = openWords + tailWords + fallbackWords
                    if (combined.isNotEmpty()) {
                        partial = combined
                    }
                }
                "language" -> {
                    val lang = event.optString("lang").trim()
                    if (lang.isNotEmpty()) {
                        detectedLang = lang
                    }
                }
                "eou" -> {
                    sawEou = true
                    if (event.has("p")) {
                        eouProb = event.optDouble("p", 0.0).toFloat()
                    }
                }
                else -> {
                    // Ignore unknown events or events without text.
                }
            }
        }

        return ParsedTinyAsrBatch(
            committedWords = commits,
            replacedWords = replaced,
            partialWords = partial,
            detectedLanguage = detectedLang,
            endOfUtterance = sawEou,
            eouProbability = eouProb,
        )
    }

    fun joinWords(words: List<WordTimestamp>): String {
        if (words.isEmpty()) return ""
        return words.joinToString(" ") { it.word.trim() }
            .replace(Regex(" {2,}"), " ")
            .trim()
    }

    private fun parseWordsArray(arr: JSONArray?): List<WordTimestamp> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = mutableListOf<WordTimestamp>()
        for (i in 0 until arr.length()) {
            val elem = arr.opt(i) ?: continue
            when (elem) {
                is JSONObject -> {
                    val rawText = elem.optString("text").ifBlank { elem.optString("word") }.trim()
                    if (rawText.isNotEmpty()) {
                        out.add(
                            WordTimestamp(
                                word = rawText,
                                startSec = elem.optDouble("start", 0.0).toFloat(),
                                endSec = elem.optDouble("end", 0.0).toFloat(),
                            ),
                        )
                    }
                }
                is String -> {
                    val rawText = elem.trim()
                    if (rawText.isNotEmpty()) {
                        out.add(WordTimestamp(word = rawText, startSec = 0f, endSec = 0f))
                    }
                }
            }
        }
        return out
    }
}
