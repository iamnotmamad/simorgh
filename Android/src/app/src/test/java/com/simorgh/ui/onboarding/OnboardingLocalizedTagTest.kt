package com.simorgh.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingLocalizedTagTest {

    @Test
    fun getLocalizedTag_rtlKnownTags_usePersianLabels() {
        val expected = mapOf(
            "lightweight" to "سبک",
            "heavyweight" to "سنگین",
            "coding" to "کدنویسی",
            "multilingual" to "چند زبانه",
            "translation" to "ترجمه",
            "vision" to "بینایی",
            "audio" to "شنوایی",
            "tool_use" to "ابزار محور",
        )

        expected.forEach { (tag, label) ->
            assertEquals(label, getLocalizedTag(tag, isRtl = true))
        }
    }

    @Test
    fun getLocalizedTag_rtlUppercaseTag_isMatchedCaseInsensitively() {
        assertEquals("کدنویسی", getLocalizedTag("CODING", isRtl = true))
        assertEquals("ابزار محور", getLocalizedTag("TOOL_USE", isRtl = true))
    }

    @Test
    fun getLocalizedTag_nonRtl_returnsTagUnchanged() {
        assertEquals(
            "tool_use",
            getLocalizedTag("tool_use", isRtl = false),
        )
        assertEquals(
            "lightweight",
            getLocalizedTag("lightweight", isRtl = false),
        )
    }

    @Test
    fun getLocalizedTag_rtlUnknownTag_returnsOriginal() {
        assertEquals(
            "experimental",
            getLocalizedTag("experimental", isRtl = true),
        )
    }
}
