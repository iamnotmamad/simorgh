package com.simorgh.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HuggingFaceUrlTest {

    @Test
    fun isHuggingFaceUrl_validHttpsUrl_returnsTrue() {
        assertTrue(
            isHuggingFaceUrl(
                "https://huggingface.co/org/model/resolve/main/model.bin?download=true",
            ),
        )
    }

    @Test
    fun isHuggingFaceUrl_uppercaseSchemeAndHost_returnsTrue() {
        assertTrue(isHuggingFaceUrl("HTTPS://HUGGINGFACE.CO/org/model"))
    }

    @Test
    fun isHuggingFaceUrl_http_returnsFalse() {
        assertFalse(isHuggingFaceUrl("http://huggingface.co/org/model"))
    }

    @Test
    fun isHuggingFaceUrl_subdomains_returnFalse() {
        assertFalse(isHuggingFaceUrl("https://cdn-lfs.huggingface.co/file.bin"))
        assertFalse(isHuggingFaceUrl("https://huggingface.co.evil.com/file.bin"))
    }

    @Test
    fun isHuggingFaceUrl_fakeUserInfo_returnsFalse() {
        assertFalse(isHuggingFaceUrl("https://huggingface.co@evil.com/file.bin"))
    }

    @Test
    fun isHuggingFaceUrl_otherHost_returnsFalse() {
        assertFalse(isHuggingFaceUrl("https://example.com/file.bin"))
    }

    @Test
    fun isHuggingFaceUrl_relativeOrMalformed_returnsFalse() {
        assertFalse(isHuggingFaceUrl("/org/model"))
        assertFalse(isHuggingFaceUrl("huggingface.co/org/model"))
        assertFalse(isHuggingFaceUrl("https://huggingface.co/%zz"))
        assertFalse(isHuggingFaceUrl(""))
    }

    @Test
    fun isHuggingFaceUrl_portQueryAndFragmentOnValidHost_returnsTrue() {
        assertTrue(
            isHuggingFaceUrl(
                "https://huggingface.co:443/org/model?download=true#section",
            ),
        )
    }
}
