package com.simorgh.ui.common.textandvoiceinput

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationLanguageTest {

    @Test
    fun dictationLanguageCandidates_emptyTag_returnsEnglishOnly() {
        assertEquals(listOf("en-US"), dictationLanguageCandidates(""))
        assertEquals(listOf("en-US"), dictationLanguageCandidates("   "))
    }

    @Test
    fun dictationLanguageCandidates_hyphenatedTag_keepsTagThenEnglish() {
        assertEquals(
            listOf("fa-IR", "en-US"),
            dictationLanguageCandidates(" fa-IR "),
        )
        assertEquals(
            listOf("de-DE", "en-US"),
            dictationLanguageCandidates("de-DE"),
        )
    }

    @Test
    fun dictationLanguageCandidates_englishTag_doesNotDuplicateFallback() {
        assertEquals(
            listOf("en-US"),
            dictationLanguageCandidates("en-US"),
        )
    }

    @Test
    fun dictationLanguageCandidates_barePersian_expandsToIranianPersian() {
        assertEquals(
            listOf("fa-IR", "en-US"),
            dictationLanguageCandidates("fa"),
        )
        assertEquals(
            listOf("fa-IR", "en-US"),
            dictationLanguageCandidates("FA"),
        )
    }

    @Test
    fun dictationLanguageCandidates_bareEnglish_returnsEnglishOnly() {
        assertEquals(listOf("en-US"), dictationLanguageCandidates("en"))
    }

    @Test
    fun dictationLanguageCandidates_otherBareLanguage_keepsLanguageThenEnglish() {
        assertEquals(
            listOf("de", "en-US"),
            dictationLanguageCandidates("de"),
        )
    }

    @Test
    fun isLanguageUnsupportedError_onlyErrors12And13AreUnsupported() {
        assertTrue(isLanguageUnsupportedError(12))
        assertTrue(isLanguageUnsupportedError(13))
        assertFalse(isLanguageUnsupportedError(11))
        assertFalse(isLanguageUnsupportedError(14))
    }

    @Test
    fun shouldRememberUnsupportedLanguage_onlyError12IsRemembered() {
        assertTrue(shouldRememberUnsupportedLanguage(12))
        assertFalse(shouldRememberUnsupportedLanguage(13))
        assertFalse(shouldRememberUnsupportedLanguage(11))
    }

    @Test
    fun nextDictationLanguageIndex_unsupportedWithNextCandidate_advances() {
        assertEquals(
            1,
            nextDictationLanguageIndex(
                error = 12,
                currentIndex = 0,
                candidateCount = 2,
                stopRequested = false,
            ),
        )
        assertEquals(
            2,
            nextDictationLanguageIndex(
                error = 13,
                currentIndex = 1,
                candidateCount = 3,
                stopRequested = false,
            ),
        )
    }

    @Test
    fun nextDictationLanguageIndex_otherError_returnsNull() {
        assertNull(
            nextDictationLanguageIndex(
                error = 11,
                currentIndex = 0,
                candidateCount = 2,
                stopRequested = false,
            ),
        )
    }

    @Test
    fun nextDictationLanguageIndex_stopRequested_returnsNull() {
        assertNull(
            nextDictationLanguageIndex(
                error = 12,
                currentIndex = 0,
                candidateCount = 2,
                stopRequested = true,
            ),
        )
    }

    @Test
    fun nextDictationLanguageIndex_noNextCandidate_returnsNull() {
        assertNull(
            nextDictationLanguageIndex(
                error = 13,
                currentIndex = 1,
                candidateCount = 2,
                stopRequested = false,
            ),
        )
    }
}
