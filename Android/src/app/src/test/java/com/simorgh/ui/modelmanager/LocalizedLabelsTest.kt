package com.simorgh.ui.modelmanager

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalizedLabelsTest {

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
    fun getLocalizedTag_nonRtl_formatsUnderscoresAndCapitalizesWords() {
        assertEquals(
            "Tool Use",
            getLocalizedTag("tool_use", isRtl = false),
        )
        assertEquals(
            "Light Weight Model",
            getLocalizedTag("light_weight_model", isRtl = false),
        )
    }

    @Test
    fun getLocalizedTag_rtlUnknownTag_returnsOriginal() {
        assertEquals(
            "experimental",
            getLocalizedTag("experimental", isRtl = true),
        )
    }

    @Test
    fun getLocalizedSortOrder_rtlKnownOrders_usePersianLabels() {
        val expected = mapOf(
            "Default" to "پیش‌فرض",
            "A-Z" to "الفبا (صعودی)",
            "Z-A" to "الفبا (نزولی)",
            "Size" to "حجم فایل",
        )

        expected.forEach { (order, label) ->
            assertEquals(label, getLocalizedSortOrder(order, isRtl = true))
        }
    }

    @Test
    fun getLocalizedSortOrder_nonRtl_returnsInput() {
        assertEquals(
            "Default",
            getLocalizedSortOrder("Default", isRtl = false),
        )
        assertEquals(
            "Size",
            getLocalizedSortOrder("Size", isRtl = false),
        )
    }

    @Test
    fun getLocalizedSortOrder_rtlUnknownOrDifferentCase_returnsInput() {
        assertEquals(
            "Recent",
            getLocalizedSortOrder("Recent", isRtl = true),
        )
        assertEquals(
            "default",
            getLocalizedSortOrder("default", isRtl = true),
        )
    }
}
