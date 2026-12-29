package com.simorgh.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceModelTest {

    @Test
    fun isPixel10_nullModel_returnsFalse() {
        assertFalse(isPixel10(null))
    }

    @Test
    fun isPixel10_uppercasePixel10_returnsTrue() {
        assertTrue(isPixel10("Google PIXEL 10 Pro"))
    }

    @Test
    fun isPixel10_otherPixel_returnsFalse() {
        assertFalse(isPixel10("Google Pixel 9"))
    }

    @Test
    fun isPixelDevice_nullModel_returnsFalse() {
        assertFalse(isPixelDevice(null))
    }

    @Test
    fun isPixelDevice_pixelModel_returnsTrue() {
        assertTrue(isPixelDevice("Google Pixel 9"))
        assertTrue(isPixelDevice("Google PIXEL 10 Pro"))
    }

    @Test
    fun isPixelDevice_nonPixelModel_returnsFalse() {
        assertFalse(isPixelDevice("Samsung Galaxy S25"))
    }

    @Test
    fun isAICoreSupported_nullAllowedModels_returnsFalse() {
        assertFalse(isAICoreSupported(null, "pixel 10"))
    }

    @Test
    fun isAICoreSupported_emptyAllowedModels_returnsFalse() {
        assertFalse(isAICoreSupported(emptySet(), "pixel 10"))
    }

    @Test
    fun isAICoreSupported_allowedModel_returnsTrue() {
        assertTrue(
            isAICoreSupported(
                allowedDeviceModels = setOf("pixel 9", "pixel 10"),
                currentModel = "Pixel 10",
            ),
        )
    }

    @Test
    fun isAICoreSupported_unlistedModel_returnsFalse() {
        assertFalse(
            isAICoreSupported(
                allowedDeviceModels = setOf("pixel 9"),
                currentModel = "Pixel 10",
            ),
        )
    }

    @Test
    fun isAICoreSupported_allowedMembersAreCaseSensitive() {
        assertFalse(
            isAICoreSupported(
                allowedDeviceModels = setOf("Pixel 10"),
                currentModel = "Pixel 10",
            ),
        )
    }

    @Test
    fun isAICoreSupported_nullCurrentModel_returnsFalse() {
        assertFalse(
            isAICoreSupported(
                allowedDeviceModels = setOf("pixel 10"),
                currentModel = null,
            ),
        )
    }
}
