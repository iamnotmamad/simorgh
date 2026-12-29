package com.simorgh.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigFactoryTest {

    @Test
    fun createLlmChatConfigs_withoutContextLength_hasExpectedOrderTypesAndRanges() {
        val configs = createLlmChatConfigs(
            defaultMaxToken = 4_096,
            defaultMaxContextLength = null,
            defaultTopK = 40,
            defaultTopP = 0.9f,
            defaultTemperature = 0.7f,
            accelerators = listOf(Accelerator.GPU, Accelerator.CPU),
            supportThinking = false,
            supportSpeculativeDecoding = false,
        )

        assertEquals(
            listOf(
                "max_tokens",
                "topk",
                "topp",
                "temperature",
                "accelerator",
            ),
            configs.map { it.key.id },
        )
        assertEquals(ConfigEditorType.LABEL, configs[0].type)
        assertEquals("4096", configs[0].defaultValue)

        val topK = configs[1] as NumberSliderConfig
        assertEquals(1f, topK.sliderMin)
        assertEquals(100f, topK.sliderMax)
        assertEquals(40f, topK.defaultValue)
        assertEquals(ValueType.INT, topK.valueType)

        val topP = configs[2] as NumberSliderConfig
        assertEquals(0f, topP.sliderMin)
        assertEquals(1f, topP.sliderMax)
        assertEquals(0.9f, topP.defaultValue)
        assertEquals(ValueType.FLOAT, topP.valueType)

        val temperature = configs[3] as NumberSliderConfig
        assertEquals(0f, temperature.sliderMin)
        assertEquals(2f, temperature.sliderMax)
        assertEquals(0.7f, temperature.defaultValue)
        assertEquals(ValueType.FLOAT, temperature.valueType)

        val accelerator = configs[4] as SegmentedButtonConfig
        assertEquals(ConfigEditorType.SEGMENTED_BUTTON, accelerator.type)
        assertEquals(listOf("GPU", "CPU"), accelerator.options)
        assertEquals("GPU", accelerator.defaultValue)
    }

    @Test
    fun createLlmChatConfigs_withContextLength_maxTokensIsSlider() {
        val configs = createLlmChatConfigs(
            defaultMaxToken = 4_096,
            defaultMaxContextLength = 8_192,
            accelerators = listOf(Accelerator.CPU),
        )

        val maxTokens = configs[0] as NumberSliderConfig
        assertEquals(ConfigEditorType.NUMBER_SLIDER, maxTokens.type)
        assertEquals(2_000f, maxTokens.sliderMin)
        assertEquals(8_192f, maxTokens.sliderMax)
        assertEquals(4_096f, maxTokens.defaultValue)
    }

    @Test
    fun createLlmChatConfigs_emptyAccelerators_defaultsToCpu() {
        val configs = createLlmChatConfigs(accelerators = emptyList())
        val accelerator = configs.last() as SegmentedButtonConfig

        assertEquals(emptyList<String>(), accelerator.options)
        assertEquals("CPU", accelerator.defaultValue)
    }

    @Test
    fun createLlmChatConfigs_supportedFlags_addBooleanSwitches() {
        val configs = createLlmChatConfigs(
            accelerators = listOf(Accelerator.CPU),
            supportThinking = true,
            supportSpeculativeDecoding = true,
        )

        assertEquals(
            listOf("enable_thinking", "enable_speculative_decoding"),
            configs.takeLast(2).map { it.key.id },
        )
        assertTrue(configs.takeLast(2).all { it.type == ConfigEditorType.BOOLEAN_SWITCH })
        assertTrue(configs.takeLast(2).all { it.valueType == ValueType.BOOLEAN })
        assertTrue(configs.takeLast(2).all { it.defaultValue == false })
    }

    @Test
    fun createLlmChatConfigs_unsupportedFlags_doNotAddBooleanSwitches() {
        val configs = createLlmChatConfigs(
            accelerators = listOf(Accelerator.CPU),
            supportThinking = false,
            supportSpeculativeDecoding = false,
        )

        assertFalse(configs.any { it.key.id == "enable_thinking" })
        assertFalse(configs.any { it.key.id == "enable_speculative_decoding" })
    }

    @Test
    fun createLlmChatConfigsForNpuModel_hasOnlyMaxTokensAndAccelerator() {
        val configs = createLlmChatConfigsForNpuModel(
            defaultMaxToken = 2_048,
            accelerators = listOf(Accelerator.NPU, Accelerator.CPU),
        )

        assertEquals(listOf("max_tokens", "accelerator"), configs.map { it.key.id })
        assertEquals(ConfigEditorType.LABEL, configs[0].type)
        assertEquals("2048", configs[0].defaultValue)

        val accelerator = configs[1] as SegmentedButtonConfig
        assertEquals(listOf("NPU", "CPU"), accelerator.options)
        assertEquals("NPU", accelerator.defaultValue)
    }

    @Test
    fun createAICoreConfigs_hasExpectedOrderRangesAndNoTopP() {
        val configs = createAICoreConfigs(
            defaultMaxToken = 4_096,
            defaultTopK = 40,
            defaultTemperature = 0.7f,
            accelerators = listOf(Accelerator.TPU, Accelerator.CPU),
            defaultMaxOutputTokens = 1_024,
        )

        assertEquals(
            listOf(
                "max_tokens",
                "max_output_tokens",
                "topk",
                "temperature",
                "accelerator",
            ),
            configs.map { it.key.id },
        )
        assertFalse(configs.any { it.key.id == "topp" })
        assertEquals(ConfigEditorType.LABEL, configs[0].type)

        val maxOutputTokens = configs[1] as NumberSliderConfig
        assertEquals(100f, maxOutputTokens.sliderMin)
        assertEquals(4_096f, maxOutputTokens.sliderMax)
        assertEquals(1_024f, maxOutputTokens.defaultValue)
        assertEquals(ValueType.INT, maxOutputTokens.valueType)

        val temperature = configs[3] as NumberSliderConfig
        assertEquals(0f, temperature.sliderMin)
        assertEquals(1f, temperature.sliderMax)
        assertEquals(0.7f, temperature.defaultValue)
        assertEquals(ValueType.FLOAT, temperature.valueType)

        val accelerator = configs[4] as SegmentedButtonConfig
        assertEquals(listOf("TPU", "CPU"), accelerator.options)
        assertEquals("TPU", accelerator.defaultValue)
    }
}
