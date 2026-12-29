package com.example

import com.example.engine.resolveTinyAsrLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TinyAsrLanguageResolverTest {
    private val languages = listOf("en", "uz-Latn", "uz-Latin-Russian", "uz-Cyrl")

    @Test fun uzResolvesToUzbekLatin() {
        assertEquals("uz-Latn", resolveTinyAsrLanguage("uz", languages))
    }

    @Test fun exactModelLanguageIsPreserved() {
        assertEquals("uz-Cyrl", resolveTinyAsrLanguage("uz-Cyrl", languages))
    }

    @Test fun bundleCodeUsesFirstSupportedLanguage() {
        assertEquals("en", resolveTinyAsrLanguage("en-ru-uk", languages))
    }

    @Test fun unsupportedLanguageDoesNotFallBackToIndexZero() {
        assertNull(resolveTinyAsrLanguage("fr", languages))
    }

    @Test fun blankLanguageIsRejected() {
        assertNull(resolveTinyAsrLanguage("  ", languages))
    }
}
