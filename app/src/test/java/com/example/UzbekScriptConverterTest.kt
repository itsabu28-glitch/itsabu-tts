package com.example

import com.example.text.UzbekScriptConverter
import org.junit.Assert.assertEquals
import org.junit.Test

class UzbekScriptConverterTest {

    @Test
    fun cyrillicToLatin_basicWordsAndDigraphs() {
        assertEquals("Salom, O'zbekiston!", UzbekScriptConverter.cyrillicToLatin("Салом, Ўзбекистон!"))
        assertEquals("Toshkent shahri", UzbekScriptConverter.cyrillicToLatin("Тошкент шаҳри"))
        assertEquals("g'alaba choyxona", UzbekScriptConverter.cyrillicToLatin("ғалаба чойхона"))
        assertEquals("yoshlik yulduz yaxshi", UzbekScriptConverter.cyrillicToLatin("ёшлик юлдуз яхши"))
    }

    @Test
    fun cyrillicToLatin_initialEAndHardSign() {
        assertEquals("Ertalab qat'iy", UzbekScriptConverter.cyrillicToLatin("Эрталаб қатъий"))
        assertEquals("yetdi", UzbekScriptConverter.cyrillicToLatin("етди"))
        assertEquals("men", UzbekScriptConverter.cyrillicToLatin("мен"))
    }

    @Test
    fun latinToCyrillic_basicWordsAndApostropheVariants() {
        assertEquals("Салом, Ўзбекистон!", UzbekScriptConverter.latinToCyrillic("Salom, O'zbekiston!"))
        assertEquals("Ўзбекистон", UzbekScriptConverter.latinToCyrillic("Oʻzbekiston"))
        assertEquals("ғалаба", UzbekScriptConverter.latinToCyrillic("g’alaba"))
        assertEquals("Тошкент шаҳри", UzbekScriptConverter.latinToCyrillic("Toshkent shahri"))
        assertEquals("чойхона", UzbekScriptConverter.latinToCyrillic("choyxona"))
    }

    @Test
    fun latinToCyrillic_hardSignAndInitialE() {
        assertEquals("Эрталаб қатъий", UzbekScriptConverter.latinToCyrillic("Ertalab qat'iy"))
        assertEquals("ёшлик юлдуз яхши", UzbekScriptConverter.latinToCyrillic("yoshlik yulduz yaxshi"))
    }

    @Test
    fun roundTrip_preservesNumbersAndPunctuation() {
        val original = "2026-yil 15-may, soat 09:30."
        val cyr = UzbekScriptConverter.latinToCyrillic(original)
        val back = UzbekScriptConverter.cyrillicToLatin(cyr)
        assertEquals(original, back)
    }
}
