package com.simorgh.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class EnsureValidFileNameTest {

    @Test
    fun ensureValidFileName_normalName_isPreservedAndTrimmed() {
        assertEquals(
            "model-v2_final.bin",
            ensureValidFileName("  model-v2_final.bin  "),
        )
    }

    @Test
    fun ensureValidFileName_persianName_isPreserved() {
        assertEquals(
            "مدل_فارسی.bin",
            ensureValidFileName("مدل فارسی.bin"),
        )
    }

    @Test
    fun ensureValidFileName_spacesAndSpecialCharacters_becomeUnderscores() {
        assertEquals(
            "my_model__v2_.bin",
            ensureValidFileName("my model (v2).bin"),
        )
    }

    @Test
    fun ensureValidFileName_pathSeparators_becomeUnderscores() {
        assertEquals(
            "_.._model.bin",
            ensureValidFileName("../../model.bin"),
        )
        assertEquals(
            "folder_model.bin",
            ensureValidFileName("""folder\model.bin"""),
        )
    }

    @Test
    fun ensureValidFileName_leadingDots_areRemoved() {
        assertEquals("hidden.bin", ensureValidFileName("...hidden.bin"))
        assertEquals("imported_model", ensureValidFileName("..."))
    }

    @Test
    fun ensureValidFileName_emptyOrBlank_returnsFallback() {
        assertEquals("imported_model", ensureValidFileName(""))
        assertEquals("imported_model", ensureValidFileName("   "))
    }

    @Test
    fun ensureValidFileName_longNameWithShortSuffix_preservesSuffixWithin120Chars() {
        val result = ensureValidFileName("a".repeat(130) + ".bin")

        assertEquals("a".repeat(116) + ".bin", result)
        assertEquals(120, result.length)
    }

    @Test
    fun ensureValidFileName_longNameWithLongSuffix_truncatesTo120Chars() {
        val result = ensureValidFileName(
            "a".repeat(130) + "." + "b".repeat(17),
        )

        assertEquals("a".repeat(120), result)
    }

    @Test
    fun ensureValidFileName_exactly120Chars_isPreserved() {
        val name = "a".repeat(116) + ".bin"

        assertEquals(120, name.length)
        assertEquals(name, ensureValidFileName(name))
    }
}
