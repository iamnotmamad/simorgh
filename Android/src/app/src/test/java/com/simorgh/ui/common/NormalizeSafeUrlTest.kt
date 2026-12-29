package com.simorgh.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NormalizeSafeUrlTest {

    @Test
    fun normalizeSafeUrl_httpAndHttps_arePreserved() {
        assertEquals(
            "http://example.com/path",
            normalizeSafeUrl("http://example.com/path"),
        )
        assertEquals(
            "https://example.com/path",
            normalizeSafeUrl("https://example.com/path"),
        )
    }

    @Test
    fun normalizeSafeUrl_uppercaseScheme_isPreserved() {
        assertEquals(
            "HTTPS://example.com/path",
            normalizeSafeUrl("HTTPS://example.com/path"),
        )
    }

    @Test
    fun normalizeSafeUrl_domainWithoutScheme_getsHttpsPrefix() {
        assertEquals(
            "https://example.com/path",
            normalizeSafeUrl("example.com/path"),
        )
    }

    @Test
    fun normalizeSafeUrl_hostWithPort_getsHttpsPrefix() {
        assertEquals(
            "https://example.com:8080/path",
            normalizeSafeUrl("example.com:8080/path"),
        )
    }

    @Test
    fun normalizeSafeUrl_mailtoAndTel_arePreserved() {
        assertEquals(
            "MAILTO:user@example.com",
            normalizeSafeUrl("MAILTO:user@example.com"),
        )
        assertEquals(
            "TEL:+989123456789",
            normalizeSafeUrl("TEL:+989123456789"),
        )
    }

    @Test
    fun normalizeSafeUrl_unsafeSchemesWithSlashes_returnNull() {
        assertNull(normalizeSafeUrl("file:///tmp/model.bin"))
        assertNull(normalizeSafeUrl("intent://example.com"))
        assertNull(normalizeSafeUrl("custom://example.com"))
    }

    @Test
    fun normalizeSafeUrl_unsafeSchemesWithColonOnly_returnNull() {
        assertNull(normalizeSafeUrl("javascript:alert(1)"))
        assertNull(normalizeSafeUrl("data:text/plain;base64,SGVsbG8="))
        assertNull(normalizeSafeUrl("file:/tmp/model.bin"))
    }

    @Test
    fun normalizeSafeUrl_emptyOrBlank_returnsNull() {
        assertNull(normalizeSafeUrl(""))
        assertNull(normalizeSafeUrl("   "))
    }

    @Test
    fun normalizeSafeUrl_validUrl_isTrimmed() {
        assertEquals(
            "https://example.com/path",
            normalizeSafeUrl("  https://example.com/path  "),
        )
    }
}
