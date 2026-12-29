package com.example

import com.example.text.VoiceCommandParser
import com.example.text.VoiceCommandRule
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VoiceCommandParserTest {

    private val parser = VoiceCommandParser(
        rulesByLanguage = mapOf(
            "uz-latn" to listOf(
                VoiceCommandRule("yangi qator", "\n", trimSpaceBefore = true, trimSpaceAfter = true),
                VoiceCommandRule("nuqta", ".", trimSpaceBefore = true, trimSpaceAfter = false),
                VoiceCommandRule("vergul", ",", trimSpaceBefore = true, trimSpaceAfter = false),
                VoiceCommandRule("so'roq", "?", trimSpaceBefore = true, trimSpaceAfter = false),
            ),
            "en" to listOf(
                VoiceCommandRule("new line", "\n", trimSpaceBefore = true, trimSpaceAfter = true),
                VoiceCommandRule("period", ".", trimSpaceBefore = true, trimSpaceAfter = false),
                VoiceCommandRule("comma", ",", trimSpaceBefore = true, trimSpaceAfter = false),
            ),
        ),
    )

    @Test
    fun uzbekCommands_replacePunctuationAndNewLine() {
        val input = "salom vergul qalaysan so'roq yangi qator yaxshiman nuqta"
        val result = parser.parse(input, languageCode = "uz-latn", autoCapitalize = true)
        assertEquals("Salom, qalaysan?\nYaxshiman.", result)
    }

    @Test
    fun englishCommands_onlyRunForEnglishLanguage() {
        val input = "hello comma world period new line done"
        val enResult = parser.parse(input, languageCode = "en", autoCapitalize = true)
        assertEquals("Hello, world.\nDone", enResult)

        // When Uzbek is active, English command words must remain untouched
        val uzResult = parser.parse(input, languageCode = "uz-latn", autoCapitalize = false)
        assertEquals(input, uzResult)
    }

    @Test
    fun jsonFactory_parsesCustomLanguageRules() {
        val json = """
            {
              "languages": {
                "ru": [
                  { "phrase": "точка", "replacement": ".", "trimSpaceBefore": true, "trimSpaceAfter": false },
                  { "phrase": "новая строка", "replacement": "\n", "trimSpaceBefore": true, "trimSpaceAfter": true }
                ]
              }
            }
        """.trimIndent()
        val parsed = VoiceCommandParser.fromJsonString(json)
        val out = parsed.parse("привет точка новая строка пока точка", "ru", autoCapitalize = true)
        assertEquals("Привет.\nПока.", out)
    }
}
