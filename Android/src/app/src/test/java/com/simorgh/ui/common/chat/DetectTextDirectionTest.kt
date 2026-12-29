package com.simorgh.ui.common.chat

import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class DetectTextDirectionTest {

    @Test
    fun detectTextDirection_persianArabicAndHebrew_returnsRtl() {
        assertEquals(LayoutDirection.Rtl, detectTextDirection("سلام دنیا"))
        assertEquals(LayoutDirection.Rtl, detectTextDirection("مرحبا بالعالم"))
        assertEquals(LayoutDirection.Rtl, detectTextDirection("שלום עולם"))
    }

    @Test
    fun detectTextDirection_mixedEnglishAndPersian_returnsRtl() {
        assertEquals(
            LayoutDirection.Rtl,
            detectTextDirection("Hello سلام"),
        )
    }

    @Test
    fun detectTextDirection_englishOnly_returnsLtr() {
        assertEquals(
            LayoutDirection.Ltr,
            detectTextDirection("Hello world"),
        )
    }

    @Test
    fun detectTextDirection_numbersAndPunctuationOnly_returnsLtr() {
        assertEquals(
            LayoutDirection.Ltr,
            detectTextDirection("123, 45.6!"),
        )
    }

    @Test
    fun detectTextDirection_emptyString_returnsLtr() {
        assertEquals(LayoutDirection.Ltr, detectTextDirection(""))
    }

    @Test
    fun detectTextDirection_firstRangeBoundaries() {
        assertEquals(LayoutDirection.Ltr, detectTextDirection("\u0590"))
        assertEquals(LayoutDirection.Rtl, detectTextDirection("\u0591"))
        assertEquals(LayoutDirection.Rtl, detectTextDirection("\u07FF"))
        assertEquals(LayoutDirection.Ltr, detectTextDirection("\u0800"))
    }

    @Test
    fun detectTextDirection_secondRangeBoundaries() {
        assertEquals(LayoutDirection.Ltr, detectTextDirection("\uFB1C"))
        assertEquals(LayoutDirection.Rtl, detectTextDirection("\uFB1D"))
        assertEquals(LayoutDirection.Rtl, detectTextDirection("\uFDFF"))
        assertEquals(LayoutDirection.Ltr, detectTextDirection("\uFE00"))
    }

    @Test
    fun detectTextDirection_thirdRangeBoundaries() {
        assertEquals(LayoutDirection.Ltr, detectTextDirection("\uFE6F"))
        assertEquals(LayoutDirection.Rtl, detectTextDirection("\uFE70"))
        assertEquals(LayoutDirection.Rtl, detectTextDirection("\uFEFC"))
        assertEquals(LayoutDirection.Ltr, detectTextDirection("\uFEFD"))
    }
}
