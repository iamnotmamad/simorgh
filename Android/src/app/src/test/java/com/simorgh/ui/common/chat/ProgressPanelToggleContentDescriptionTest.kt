package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressPanelToggleContentDescriptionTest {

    @Test
    fun progressPanelToggleContentDescription_expanded_returnsCollapsePanel() {
        assertEquals(
            "Collapse panel",
            progressPanelToggleContentDescription(isExpanded = true),
        )
    }

    @Test
    fun progressPanelToggleContentDescription_collapsed_returnsExpandPanel() {
        assertEquals(
            "Expand panel",
            progressPanelToggleContentDescription(isExpanded = false),
        )
    }
}
