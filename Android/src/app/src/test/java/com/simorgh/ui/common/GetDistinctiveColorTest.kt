package com.simorgh.ui.common

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class GetDistinctiveColorTest {

    @Test
    fun getDistinctiveColor_zeroIndex_returnsFirstColor() {
        assertEquals(Color(0xff3cb44b), getDistinctiveColor(0))
    }

    @Test
    fun getDistinctiveColor_lastIndex_returnsLastColor() {
        assertEquals(Color(0xff000075), getDistinctiveColor(17))
    }

    @Test
    fun getDistinctiveColor_indexAtSize_wrapsToFirstColor() {
        assertEquals(Color(0xff3cb44b), getDistinctiveColor(18))
    }

    @Test
    fun getDistinctiveColor_negativeOne_returnsLastColor() {
        assertEquals(Color(0xff000075), getDistinctiveColor(-1))
    }

    @Test
    fun getDistinctiveColor_negativeSize_returnsFirstColor() {
        assertEquals(Color(0xff3cb44b), getDistinctiveColor(-18))
    }
}
