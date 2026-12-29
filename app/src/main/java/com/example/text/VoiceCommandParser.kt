package com.example.text

import android.content.Context
import com.example.R
import org.json.JSONObject

data class VoiceCommandRule(
    val phrase: String,
    val replacement: String,
    val trimSpaceBefore: Boolean = true,
    val trimSpaceAfter: Boolean = false,
)

/**
 * Parses and replaces spoken voice commands strictly for the active language.
 * Rules are loaded from `res/raw/voice_commands.json` so new commands can be added
 * without modifying code.
 */
class VoiceCommandParser(
    private val rulesByLanguage: Map<String, List<VoiceCommandRule>>,
) {

    fun parse(
        input: String,
        languageCode: String,
        autoCapitalize: Boolean = true,
    ): String {
        if (input.isBlank()) return input
        val rules = rulesFor(languageCode)
        var text = input

        if (rules.isNotEmpty()) {
            // Sort longest phrase first so "yangi qator" / "question mark" match before shorter substrings.
            val sortedRules = rules.sortedByDescending { it.phrase.length }
            for (rule in sortedRules) {
                val escaped = Regex.escape(rule.phrase)
                val beforePattern = if (rule.trimSpaceBefore) "\\s*" else ""
                val afterPattern = if (rule.trimSpaceAfter) "\\s*" else ""
                val regex = Regex(
                    pattern = "$beforePattern(?<=^|[\\s.,!?;:\\n])$escaped(?=$|[\\s.,!?;:\\n])$afterPattern",
                    options = setOf(RegexOption.IGNORE_CASE),
                )
                text = regex.replace(text) { matchResult ->
                    val prefixSpaceNeeded = !rule.trimSpaceBefore && matchResult.value.startsWith(" ")
                    val replacement = if (prefixSpaceNeeded) " ${rule.replacement}" else rule.replacement
                    replacement
                }
            }

            // Normalize spacing around punctuation
            text = text
                .replace(Regex(" +([.,!?;:])"), "$1")
                .replace(Regex("([.,!?;:])(?=[^\\s.,!?;:\\n])"), "$1 ")
                .replace(Regex("[ \\t]+\\n"), "\n")
                .replace(Regex("\\n[ \\t]+"), "\n")
                .replace(Regex(" {2,}"), " ")
                .trim()
        }

        if (autoCapitalize && text.isNotEmpty()) {
            text = applySentenceCapitalization(text)
        }

        return text
    }

    fun rulesFor(languageCode: String): List<VoiceCommandRule> {
        val exact = rulesByLanguage[languageCode]
        if (exact != null) return exact
        if (languageCode == "uz") {
            return rulesByLanguage["uz-latn"].orEmpty()
        }
        val base = languageCode.substringBefore("-")
        return rulesByLanguage[base].orEmpty()
    }

    private fun applySentenceCapitalization(input: String): String {
        val out = StringBuilder(input.length)
        var capitalizeNext = true
        for (ch in input) {
            if (capitalizeNext && ch.isLetter()) {
                out.append(ch.uppercaseChar())
                capitalizeNext = false
            } else {
                out.append(ch)
                if (ch == '.' || ch == '!' || ch == '?' || ch == '\n') {
                    capitalizeNext = true
                }
            }
        }
        return out.toString()
    }

    companion object {
        fun fromRawResource(context: Context): VoiceCommandParser {
            return runCatching {
                val json = context.resources.openRawResource(R.raw.voice_commands)
                    .bufferedReader()
                    .use { it.readText() }
                fromJsonString(json)
            }.getOrElse { VoiceCommandParser(emptyMap()) }
        }

        fun fromJsonString(jsonString: String): VoiceCommandParser {
            val root = JSONObject(jsonString)
            val languagesObj = root.optJSONObject("languages") ?: return VoiceCommandParser(emptyMap())
            val map = mutableMapOf<String, List<VoiceCommandRule>>()
            val keys = languagesObj.keys()
            while (keys.hasNext()) {
                val lang = keys.next()
                val arr = languagesObj.optJSONArray(lang) ?: continue
                val rules = mutableListOf<VoiceCommandRule>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val phrase = item.optString("phrase").trim()
                    if (phrase.isNotEmpty()) {
                        rules.add(
                            VoiceCommandRule(
                                phrase = phrase,
                                replacement = item.optString("replacement"),
                                trimSpaceBefore = item.optBoolean("trimSpaceBefore", true),
                                trimSpaceAfter = item.optBoolean("trimSpaceAfter", false),
                            ),
                        )
                    }
                }
                map[lang] = rules
            }
            return VoiceCommandParser(map)
        }
    }
}
