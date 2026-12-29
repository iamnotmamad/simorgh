package com.simorgh.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AcceleratorParsingTest {

    private val defaults = listOf(Accelerator.CPU)

    @Test
    fun parseAccelerators_null_returnsDefaults() {
        assertEquals(defaults, parseAccelerators(null, defaults))
    }

    @Test
    fun parseAccelerators_commaSpace_keepsBoth() {
        assertEquals(
            listOf(Accelerator.CPU, Accelerator.GPU),
            parseAccelerators("cpu, gpu", defaults),
        )
    }

    @Test
    fun parseAccelerators_uppercase_isRecognized() {
        assertEquals(
            listOf(Accelerator.GPU),
            parseAccelerators("GPU", defaults),
        )
    }

    @Test
    fun parseAccelerators_spacedNpu_isRecognized() {
        assertEquals(
            listOf(Accelerator.NPU),
            parseAccelerators(" NPU ", defaults),
        )
    }

    @Test
    fun parseAccelerators_invalidOnly_returnsDefaults() {
        assertEquals(defaults, parseAccelerators("dsp, unknown", defaults))
    }

    @Test
    fun parseAccelerators_mixedValidAndInvalid_keepsValid() {
        assertEquals(
            listOf(Accelerator.CPU, Accelerator.TPU),
            parseAccelerators("cpu, dsp, TPU", defaults),
        )
    }

    @Test
    fun parseVisionAccelerator_spacedUppercaseGpu_isRecognized() {
        assertEquals(
            Accelerator.GPU,
            parseVisionAccelerator(" GPU ", Accelerator.CPU),
        )
    }

    @Test
    fun parseVisionAccelerator_tpu_isRecognized() {
        assertEquals(
            Accelerator.TPU,
            parseVisionAccelerator("tpu", Accelerator.CPU),
        )
    }

    @Test
    fun parseVisionAccelerator_invalid_returnsDefault() {
        assertEquals(
            Accelerator.CPU,
            parseVisionAccelerator("dsp", Accelerator.CPU),
        )
    }
}
