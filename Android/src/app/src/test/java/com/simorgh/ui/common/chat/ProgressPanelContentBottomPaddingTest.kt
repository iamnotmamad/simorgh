package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressPanelContentBottomPaddingTest {

    @Test
    fun progressPanelContentBottomPaddingDp_noLogMessages_returns12() {
        assertEquals(12, progressPanelContentBottomPaddingDp(hasNoLogMessages = true))
    }

    @Test
    fun progressPanelContentBottomPaddingDp_withLogMessages_returns8() {
        assertEquals(8, progressPanelContentBottomPaddingDp(hasNoLogMessages = false))
    }
}
