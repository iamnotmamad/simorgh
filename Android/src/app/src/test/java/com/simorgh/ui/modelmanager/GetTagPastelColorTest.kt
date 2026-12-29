package com.simorgh.ui.modelmanager

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class GetTagPastelColorTest {

    @Test
    fun getTagPastelColor_englishMappings() {
        assertEquals(Color(0xFFE3F2FD), getTagPastelColor("lightweight"))
        assertEquals(Color(0xFFF3E5F5), getTagPastelColor("heavyweight"))
        assertEquals(Color(0xFFE8F5E9), getTagPastelColor("coding"))
        assertEquals(Color(0xFFFFF3E0), getTagPastelColor("multilingual"))
        assertEquals(Color(0xFFE0F2F1), getTagPastelColor("vision"))
        assertEquals(Color(0xFFFCE4EC), getTagPastelColor("audio"))
        assertEquals(Color(0xFFFFFDE7), getTagPastelColor("translation"))
        assertEquals(Color(0xFFEFEBE9), getTagPastelColor("tool_use"))
    }

    @Test
    fun getTagPastelColor_persianMappings() {
        assertEquals(Color(0xFFE3F2FD), getTagPastelColor("سبک"))
        assertEquals(Color(0xFFF3E5F5), getTagPastelColor("سنگین"))
        assertEquals(Color(0xFFE8F5E9), getTagPastelColor("کدنویسی"))
        assertEquals(Color(0xFFFFF3E0), getTagPastelColor("چند زبانه"))
        assertEquals(Color(0xFFE0F2F1), getTagPastelColor("بینایی"))
        assertEquals(Color(0xFFFCE4EC), getTagPastelColor("شنوایی"))
        assertEquals(Color(0xFFFFFDE7), getTagPastelColor("ترجمه"))
        assertEquals(Color(0xFFEFEBE9), getTagPastelColor("ابزار محور"))
    }

    @Test
    fun getTagPastelColor_uppercaseAndCompositeTag_match() {
        assertEquals(
            Color(0xFFE8F5E9),
            getTagPastelColor("BEST-CODING-MODEL"),
        )
        assertEquals(
            Color(0xFFE0F2F1),
            getTagPastelColor("model-vision-v2"),
        )
    }

    @Test
    fun getTagPastelColor_multipleKeys_firstMatchWins() {
        assertEquals(
            Color(0xFFE3F2FD),
            getTagPastelColor("coding-lightweight"),
        )
        assertEquals(
            Color(0xFFE8F5E9),
            getTagPastelColor("vision-coding"),
        )
    }

    @Test
    fun getTagPastelColor_unknownOrEmpty_returnsDefaultColor() {
        assertEquals(Color(0xFFF5F5F5), getTagPastelColor("unknown"))
        assertEquals(Color(0xFFF5F5F5), getTagPastelColor(""))
    }
}
