package com.simorgh.ui.common.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IsPdfMimeTypeTest {

    @Test
    fun isPdfMimeType_exactPdfMimeType_returnsTrue() {
        assertTrue(isPdfMimeType("application/pdf"))
    }

    @Test
    fun isPdfMimeType_otherMimeType_returnsFalse() {
        assertFalse(isPdfMimeType("text/plain"))
    }

    @Test
    fun isPdfMimeType_uppercasePdfMimeType_returnsFalse() {
        assertFalse(isPdfMimeType("APPLICATION/PDF"))
    }

    @Test
    fun isPdfMimeType_emptyMimeType_returnsFalse() {
        assertFalse(isPdfMimeType(""))
    }
}
