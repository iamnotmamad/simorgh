package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileNameFromPathTest {

    @Test
    fun fileNameFromPath_regularPath_returnsLastSegment() {
        assertEquals("photo.jpg", fileNameFromPath("/storage/emulated/0/photo.jpg"))
    }

    @Test
    fun fileNameFromPath_noSlash_returnsPath() {
        assertEquals("photo.jpg", fileNameFromPath("photo.jpg"))
    }

    @Test
    fun fileNameFromPath_trailingSlash_returnsEmptyString() {
        assertEquals("", fileNameFromPath("/storage/emulated/0/"))
    }

    @Test
    fun fileNameFromPath_emptyPath_returnsEmptyString() {
        assertEquals("", fileNameFromPath(""))
    }

    @Test
    fun fileNameFromPath_nullPath_returnsNull() {
        assertNull(fileNameFromPath(null))
    }
}
