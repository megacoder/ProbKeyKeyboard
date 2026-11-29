package com.probkey.ime.model

/**
 * Central character layout definitions for all keyboard pages:
 * - Page 0: QWERTY Alpha
 * - Page 1: Numeric + Core Programming & Punctuation (`?123`)
 * - Page 2: Remaining Programming Symbols + Latin Special Characters (`~À`),
 *   supporting both Latin-1 (ISO-8859-1) and ISO-8859-15 (ISO Latin-9) character sets
 *   with Shift toggling uppercase accented letters and extra Latin symbols.
 *
 * Across Pages 1 & 2, all 32 standard ASCII programming/punctuation characters
 * (`!"#$%&'()*+,-./:;<=>?@[\]^_`{|}~`) are included without omission.
 */
object KeyboardLayoutDefinitions {

    // Page 1: Numbers + primary programming characters
    val SYMBOLS_NUM_ROW_0 = "1234567890"
    val SYMBOLS_NUM_ROW_1 = "@#\$%^&*()-"
    val SYMBOLS_NUM_ROW_2 = "_+=/\\{}[]"

    // Page 2 Row 0: Every remaining ASCII programming operator & delimiter
    val LATIN_PROG_ROW_0 = "`~!?<>|:;'"

    // Page 2 Row 1 & Row 2 (unshifted / shifted) for Latin-1 (ISO-8859-1)
    val LATIN1_ROW_1_LOWER = "\"áéíóúñüçß"
    val LATIN1_ROW_1_UPPER = "\"ÁÉÍÓÚÑÜÇØ"
    val LATIN1_ROW_2_LOWER = "àèìòùäöåæ"
    val LATIN1_ROW_2_UPPER = "¡¿£¥¢§°±©"

    // Page 2 Row 1 & Row 2 (unshifted / shifted) for ISO-8859-15 (ISO Latin-9, adds €, Š/š, Ž/ž, Œ/œ, Ÿ/ÿ)
    val ISO8859_15_ROW_1_LOWER = "\"€áéíóúñçœ"
    val ISO8859_15_ROW_1_UPPER = "\"£ÁÉÍÓÚÑÇŒ"
    val ISO8859_15_ROW_2_LOWER = "šžÿäöüßàè"
    val ISO8859_15_ROW_2_UPPER = "ŠŽŸ¡¿§°±©"

    fun latinRow1(charset: CharacterSet, shifted: Boolean): String = when (charset) {
        CharacterSet.LATIN_1 -> if (shifted) LATIN1_ROW_1_UPPER else LATIN1_ROW_1_LOWER
        CharacterSet.ISO_8859_15 -> if (shifted) ISO8859_15_ROW_1_UPPER else ISO8859_15_ROW_1_LOWER
    }

    fun latinRow2(charset: CharacterSet, shifted: Boolean): String = when (charset) {
        CharacterSet.LATIN_1 -> if (shifted) LATIN1_ROW_2_UPPER else LATIN1_ROW_2_LOWER
        CharacterSet.ISO_8859_15 -> if (shifted) ISO8859_15_ROW_2_UPPER else ISO8859_15_ROW_2_LOWER
    }

    /**
     * Returns the complete set of non-alphanumeric symbol characters reachable across Pages 1 & 2
     * (including comma and period on the bottom row).
     */
    fun allReachableSymbols(charset: CharacterSet): Set<Char> {
        val all = StringBuilder()
        all.append(SYMBOLS_NUM_ROW_1)
        all.append(SYMBOLS_NUM_ROW_2)
        all.append(LATIN_PROG_ROW_0)
        all.append(latinRow1(charset, shifted = false))
        all.append(latinRow1(charset, shifted = true))
        all.append(latinRow2(charset, shifted = false))
        all.append(latinRow2(charset, shifted = true))
        all.append(",.")
        return all.toString().toSet()
    }
}
