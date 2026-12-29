package com.simorgh.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsNewerReleaseTest {

    @Test
    fun isNewerRelease_newerVersion_returnsTrue() {
        assertTrue(isNewerRelease("1.2.3", "1.2.4"))
        assertTrue(isNewerRelease("1.2.3", "1.3.0"))
        assertTrue(isNewerRelease("1.9.9", "2.0.0"))
    }

    @Test
    fun isNewerRelease_olderOrEqualVersion_returnsFalse() {
        assertFalse(isNewerRelease("1.2.4", "1.2.3"))
        assertFalse(isNewerRelease("1.2.3", "1.2.3"))
    }

    @Test
    fun isNewerRelease_numericComponentComparison() {
        assertTrue(isNewerRelease("2.9", "2.10"))
        assertFalse(isNewerRelease("2.10", "2.9"))
    }

    @Test
    fun isNewerRelease_missingComponents_areZero() {
        assertTrue(isNewerRelease("1.2", "1.2.1"))
        assertFalse(isNewerRelease("1.2.0", "1.2"))
        assertFalse(isNewerRelease("1.2", "1.2.0"))
    }

    @Test
    fun isNewerRelease_versionPrefix_isIgnored() {
        assertTrue(isNewerRelease("v1.2.3", "v1.2.4"))
        assertTrue(isNewerRelease("V1.2.3", "1.2.4"))
        assertFalse(isNewerRelease("1.2.4", "V1.2.3"))
    }

    @Test
    fun isNewerRelease_betaSuffixAfterNumber_isIgnored() {
        assertTrue(isNewerRelease("1.2.3", "1.2.4beta"))
        assertFalse(isNewerRelease("1.2.4", "1.2.4beta"))
    }

    @Test
    fun isNewerRelease_outerSpaces_areTrimmed() {
        assertTrue(isNewerRelease(" 1.2.3 ", " 1.2.4 "))
        assertFalse(isNewerRelease(" 1.2.4 ", " 1.2.3 "))
    }

    @Test
    fun isNewerRelease_nonNumericComponent_countsAsZero() {
        assertTrue(isNewerRelease("1.beta.3", "1.1.0"))
        assertFalse(isNewerRelease("1.1.0", "1.beta.3"))
        assertFalse(isNewerRelease("1.0.3", "1.beta.3"))
    }
}
