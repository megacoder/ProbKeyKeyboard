package com.probkey.ime.model

import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutDefinitionsTest {

    @Test
    fun all32AsciiProgrammingSymbolsArePresentWithoutOmission() {
        val allAsciiSymbols = "!\"#\$%&'()*+,-./:;<=>?@[\\]^_`{|}~"
        for (charset in CharacterSet.entries) {
            val reachable = KeyboardLayoutDefinitions.allReachableSymbols(charset)
            val missing = allAsciiSymbols.filter { it !in reachable }
            assertTrue(
                "Charset $charset is missing ASCII programming symbols: $missing",
                missing.isEmpty()
            )
        }
    }

    @Test
    fun latin1IncludesCoreLatin1SpecialCharacters() {
        val reachable = KeyboardLayoutDefinitions.allReachableSymbols(CharacterSet.LATIN_1)
        val requiredLatin1 = "áéíóúñüçßàèìòùäöåæ¡¿£¥¢§°±©"
        val missing = requiredLatin1.filter { it !in reachable }
        assertTrue("Latin-1 is missing characters: $missing", missing.isEmpty())
    }

    @Test
    fun iso885915IncludesEuroAndIsoLatin9Characters() {
        val reachable = KeyboardLayoutDefinitions.allReachableSymbols(CharacterSet.ISO_8859_15)
        val requiredIso = "€ŠšŽžŒœŸÿñçß"
        val missing = requiredIso.filter { it !in reachable }
        assertTrue("ISO-8859-15 is missing characters: $missing", missing.isEmpty())
    }
}
