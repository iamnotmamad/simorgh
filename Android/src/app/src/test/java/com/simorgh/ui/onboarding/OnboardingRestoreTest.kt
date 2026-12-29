package com.simorgh.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingRestoreTest {

    @Test
    fun onboardingStageFromName_exactNames_returnMatchingStages() {
        assertEquals(
            OnboardingStage.WELCOME,
            onboardingStageFromName("WELCOME"),
        )
        assertEquals(
            OnboardingStage.PERSONALIZATION,
            onboardingStageFromName("PERSONALIZATION"),
        )
        assertEquals(
            OnboardingStage.ANALYSIS,
            onboardingStageFromName("ANALYSIS"),
        )
        assertEquals(
            OnboardingStage.RECOMMENDATION,
            onboardingStageFromName("RECOMMENDATION"),
        )
    }

    @Test
    fun onboardingStageFromName_invalidNames_returnWelcome() {
        assertEquals(OnboardingStage.WELCOME, onboardingStageFromName(null))
        assertEquals(OnboardingStage.WELCOME, onboardingStageFromName(""))
        assertEquals(
            OnboardingStage.WELCOME,
            onboardingStageFromName("UNKNOWN"),
        )
        assertEquals(
            OnboardingStage.WELCOME,
            onboardingStageFromName("analysis"),
        )
    }

    @Test
    fun onboardingOptionsFromNames_preservesOrderAndDuplicates() {
        assertEquals(
            listOf(
                OnboardingOption.SPEED,
                OnboardingOption.PERSIAN,
                OnboardingOption.SPEED,
                OnboardingOption.MULTIMODAL,
            ),
            onboardingOptionsFromNames(
                listOf("SPEED", "PERSIAN", "SPEED", "MULTIMODAL"),
            ),
        )
    }

    @Test
    fun onboardingOptionsFromNames_allKnownOptions_areRestored() {
        assertEquals(
            listOf(
                OnboardingOption.MULTILINGUAL,
                OnboardingOption.STRONG_LOGIC,
                OnboardingOption.PERSIAN,
                OnboardingOption.SPEED,
                OnboardingOption.MULTIMODAL,
            ),
            onboardingOptionsFromNames(
                listOf(
                    "MULTILINGUAL",
                    "STRONG_LOGIC",
                    "PERSIAN",
                    "SPEED",
                    "MULTIMODAL",
                ),
            ),
        )
    }

    @Test
    fun onboardingOptionsFromNames_unknownOrLowercaseNames_areRemoved() {
        assertEquals(
            listOf(OnboardingOption.PERSIAN),
            onboardingOptionsFromNames(
                listOf("UNKNOWN", "speed", "PERSIAN", ""),
            ),
        )
    }

    @Test
    fun onboardingOptionsFromNames_emptyList_returnsEmptyList() {
        assertTrue(onboardingOptionsFromNames(emptyList()).isEmpty())
    }
}
