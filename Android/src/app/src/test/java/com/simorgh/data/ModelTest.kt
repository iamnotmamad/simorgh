package com.simorgh.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {

    @Test
    fun normalizedName_replacesNonAsciiLetterOrDigitWithUnderscore() {
        val model = Model(name = "Gemma 3-270M_v2.1")

        assertEquals("Gemma_3_270M_v2_1", model.normalizedName)
    }

    @Test
    fun normalizedName_differentNamesCanCollide() {
        val first = Model(name = "Model A")
        val second = Model(name = "Model-A")

        assertEquals(first.normalizedName, second.normalizedName)
    }

    @Test
    fun isEnglishOnly_flagOr270mName_returnsTrue() {
        assertTrue(Model(name = "Model", llmSupportEnglishOnly = true).isEnglishOnly())
        assertTrue(Model(name = "Gemma-270m").isEnglishOnly())
        assertFalse(Model(name = "Gemma-1B").isEnglishOnly())
    }

    @Test
    fun preProcess_setsConfigDefaultsAndTotalBytesWithExtraFiles() {
        val labelKey = ConfigKey(id = "label", label = "Label")
        val temperatureKey = ConfigKey(id = "temperature", label = "Temperature")
        val model = Model(
            name = "Model",
            configs = listOf(
                LabelConfig(key = labelKey, defaultValue = "default-label"),
                NumberSliderConfig(
                    key = temperatureKey,
                    sliderMin = 0f,
                    sliderMax = 2f,
                    defaultValue = 0.7f,
                    valueType = ValueType.FLOAT,
                ),
            ),
            sizeInBytes = 1_000L,
            extraDataFiles = listOf(
                ModelDataFile(
                    name = "tokenizer",
                    url = "https://example.com/tokenizer",
                    downloadFileName = "tokenizer.bin",
                    sizeInBytes = 200L,
                ),
                ModelDataFile(
                    name = "vision",
                    url = "https://example.com/vision",
                    downloadFileName = "vision.bin",
                    sizeInBytes = 300L,
                ),
            ),
        )

        model.preProcess()

        assertEquals("default-label", model.configValues["Label"])
        assertEquals(0.7f, model.configValues["Temperature"])
        assertEquals(1_500L, model.totalBytes)
    }

    @Test
    fun preProcess_duplicateConfigLabels_lastDefaultWins() {
        val firstKey = ConfigKey(id = "first", label = "Same")
        val secondKey = ConfigKey(id = "second", label = "Same")
        val model = Model(
            name = "Model",
            configs = listOf(
                LabelConfig(key = firstKey, defaultValue = "first"),
                LabelConfig(key = secondKey, defaultValue = "second"),
            ),
        )

        model.preProcess()

        assertEquals("second", model.configValues["Same"])
    }

    @Test
    fun typedConfigGetters_convertValuesAndUseDefaults() {
        val model = Model(name = "Model")
        model.configValues = mapOf(
            "Count" to "42.9",
            "Temperature" to "0.5",
            "Enabled" to "yes",
            "Label" to 123,
        )

        assertEquals(
            42,
            model.getIntConfigValue(ConfigKey(id = "count", label = "Count")),
        )
        assertEquals(
            0.5f,
            model.getFloatConfigValue(
                ConfigKey(id = "temperature", label = "Temperature"),
            ),
        )
        assertTrue(
            model.getBooleanConfigValue(ConfigKey(id = "enabled", label = "Enabled")),
        )
        assertEquals(
            "123",
            model.getStringConfigValue(ConfigKey(id = "label", label = "Label")),
        )
        assertEquals(
            9,
            model.getIntConfigValue(
                ConfigKey(id = "missing", label = "Missing"),
                defaultValue = 9,
            ),
        )
        assertEquals(
            1.5f,
            model.getFloatConfigValue(
                ConfigKey(id = "missing-float", label = "MissingFloat"),
                defaultValue = 1.5f,
            ),
        )
        assertTrue(
            model.getBooleanConfigValue(
                ConfigKey(id = "missing-boolean", label = "MissingBoolean"),
                defaultValue = true,
            ),
        )
        assertEquals(
            "fallback",
            model.getStringConfigValue(
                ConfigKey(id = "missing-string", label = "MissingString"),
                defaultValue = "fallback",
            ),
        )
    }

    @Test
    fun getExtraDataFile_returnsFirstMatchOrNull() {
        val first = ModelDataFile(
            name = "tokenizer",
            url = "https://example.com/first",
            downloadFileName = "first.bin",
            sizeInBytes = 100L,
        )
        val second = ModelDataFile(
            name = "tokenizer",
            url = "https://example.com/second",
            downloadFileName = "second.bin",
            sizeInBytes = 200L,
        )
        val model = Model(
            name = "Model",
            extraDataFiles = listOf(first, second),
        )

        assertSame(first, model.getExtraDataFile("tokenizer"))
        assertNull(model.getExtraDataFile("missing"))
    }
}
