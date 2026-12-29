package com.simorgh.ui.common.modelitem

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GetPastelColorForTagTest {

    @Test
    fun getPastelColorForTag_intMinHash_usesHue128() {
        val result = getPastelColorForTag("polygenelubricants")

        assertEquals(
            Color.hsl(hue = 128f, saturation = 0.55f, lightness = 0.88f),
            result.first,
        )
        assertEquals(
            Color.hsl(hue = 128f, saturation = 0.75f, lightness = 0.22f),
            result.second,
        )
    }

    @Test
    fun getPastelColorForTag_sameTag_returnsSameColors() {
        assertEquals(
            getPastelColorForTag("vision"),
            getPastelColorForTag("vision"),
        )
    }

    @Test
    fun getPastelColorForTag_differentHueTags_returnDifferentColors() {
        val first = getPastelColorForTag("a")
        val second = getPastelColorForTag("b")

        assertTrue(first.first != second.first || first.second != second.second)
    }
}
