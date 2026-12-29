package com.simorgh.ui.llmsingleturn

import org.junit.Assert.assertEquals
import org.junit.Test

class PromptEditorStringValueTest {

    @Test
    fun promptEditorStringValue_presentValue_isReturned() {
        val values = mapOf<String, Any>("Tone" to "Casual")
        assertEquals("Casual", promptEditorStringValue(values, "Tone", "Formal"))
    }

    @Test
    fun promptEditorStringValue_missingEntry_fallsBackToDefault() {
        // The values map is filled from a LaunchedEffect, so the first
        // composition after recreation/template switch has no entry yet;
        // the old `as String` cast crashed here.
        assertEquals("Formal", promptEditorStringValue(emptyMap(), "Tone", "Formal"))
    }

    @Test
    fun promptEditorStringValue_blankValue_fallsBackToDefault() {
        val values = mapOf<String, Any>("Style" to "  ")
        assertEquals(
            "Key bullet points (3-5)",
            promptEditorStringValue(values, "Style", "Key bullet points (3-5)"),
        )
    }

    @Test
    fun promptEditorStringValue_wrongType_fallsBackToDefault() {
        val values = mapOf<String, Any>("full_prompt" to false)
        assertEquals("JavaScript", promptEditorStringValue(values, "full_prompt", "JavaScript"))
    }
}
