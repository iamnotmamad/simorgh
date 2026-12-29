package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class PromptTemplatesHeightDpTest {

    @Test
    fun promptTemplatesHeightDp_zeroTemplates_returnsZero() {
        assertEquals(0, promptTemplatesHeightDp(0))
    }

    @Test
    fun promptTemplatesHeightDp_oneTemplate_returns108() {
        assertEquals(108, promptTemplatesHeightDp(1))
    }

    @Test
    fun promptTemplatesHeightDp_multipleTemplates_returns108PerTemplate() {
        assertEquals(324, promptTemplatesHeightDp(3))
    }

    @Test
    fun promptTemplatesHeightDp_negativeCount_returnsZero() {
        assertEquals(0, promptTemplatesHeightDp(-2))
    }
}
