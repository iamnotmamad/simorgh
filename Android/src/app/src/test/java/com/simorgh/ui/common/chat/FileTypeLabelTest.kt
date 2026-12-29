package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class FileTypeLabelTest {

    @Test
    fun fileTypeLabel_exactPdfMimeType_returnsPdfDocument() {
        assertEquals("PDF Document", fileTypeLabel("application/pdf"))
    }

    @Test
    fun fileTypeLabel_otherMimeType_returnsTextDocument() {
        assertEquals("Text Document", fileTypeLabel("text/plain"))
    }

    @Test
    fun fileTypeLabel_uppercasePdfMimeType_returnsTextDocument() {
        assertEquals("Text Document", fileTypeLabel("APPLICATION/PDF"))
    }

    @Test
    fun fileTypeLabel_emptyMimeType_returnsTextDocument() {
        assertEquals("Text Document", fileTypeLabel(""))
    }
}
