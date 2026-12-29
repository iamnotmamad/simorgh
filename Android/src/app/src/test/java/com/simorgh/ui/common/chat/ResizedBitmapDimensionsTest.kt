package com.simorgh.ui.common.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ResizedBitmapDimensionsTest {

    @Test
    fun resizedBitmapDimensions_withinLimit_keepsOriginalDimensions() {
        assertEquals(
            800 to 600,
            resizedBitmapDimensions(originalWidth = 800, originalHeight = 600, size = 1024),
        )
    }

    @Test
    fun resizedBitmapDimensions_landscape_scalesWidthToLimit() {
        assertEquals(
            1024 to 512,
            resizedBitmapDimensions(originalWidth = 2000, originalHeight = 1000, size = 1024),
        )
    }

    @Test
    fun resizedBitmapDimensions_portrait_scalesHeightToLimit() {
        assertEquals(
            512 to 1024,
            resizedBitmapDimensions(originalWidth = 1000, originalHeight = 2000, size = 1024),
        )
    }

    @Test
    fun resizedBitmapDimensions_largeSquare_scalesBothToLimit() {
        assertEquals(
            1024 to 1024,
            resizedBitmapDimensions(originalWidth = 2000, originalHeight = 2000, size = 1024),
        )
    }

    @Test
    fun resizedBitmapDimensions_truncatesCalculatedDimension() {
        assertEquals(
            100 to 33,
            resizedBitmapDimensions(originalWidth = 300, originalHeight = 100, size = 100),
        )
    }

    @Test
    fun resizedBitmapDimensions_panorama_keepsHeightAtLeastOne() {
        assertEquals(
            1024 to 1,
            resizedBitmapDimensions(originalWidth = 10000, originalHeight = 1, size = 1024),
        )
    }

    @Test
    fun resizedBitmapDimensions_narrowImage_keepsWidthAtLeastOne() {
        assertEquals(
            1 to 1024,
            resizedBitmapDimensions(originalWidth = 1, originalHeight = 10000, size = 1024),
        )
    }
}
