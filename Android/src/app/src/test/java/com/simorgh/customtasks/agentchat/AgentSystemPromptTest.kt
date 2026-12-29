package com.simorgh.customtasks.agentchat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentSystemPromptTest {

    private val trimmedDefault = DEFAULT_SYSTEM_PROMPT.trimIndent()
    private val trimmedSkillsOnly = DEFAULT_SYSTEM_PROMPT_SKILLS_ONLY.trimIndent()

    @Test
    fun isDefaultSystemPrompt_trimmedDefaults_returnTrue() {
        assertTrue(isDefaultSystemPrompt(trimmedDefault))
        assertTrue(isDefaultSystemPrompt(trimmedSkillsOnly))
    }

    @Test
    fun isDefaultSystemPrompt_untrimmedDefaults_returnFalse() {
        assertFalse(isDefaultSystemPrompt(DEFAULT_SYSTEM_PROMPT))
        assertFalse(isDefaultSystemPrompt(DEFAULT_SYSTEM_PROMPT_SKILLS_ONLY))
    }

    @Test
    fun isDefaultSystemPrompt_customOrEmpty_returnsFalse() {
        assertFalse(isDefaultSystemPrompt("Custom system prompt"))
        assertFalse(isDefaultSystemPrompt(""))
    }

    @Test
    fun getEffectiveBaseSystemPrompt_defaultWithMcpTools_returnsFullDefault() {
        assertEquals(
            trimmedDefault,
            getEffectiveBaseSystemPrompt(trimmedDefault, hasMcpTools = true),
        )
        assertEquals(
            trimmedDefault,
            getEffectiveBaseSystemPrompt(trimmedSkillsOnly, hasMcpTools = true),
        )
    }

    @Test
    fun getEffectiveBaseSystemPrompt_defaultWithoutMcpTools_returnsSkillsOnly() {
        assertEquals(
            trimmedSkillsOnly,
            getEffectiveBaseSystemPrompt(trimmedDefault, hasMcpTools = false),
        )
        assertEquals(
            trimmedSkillsOnly,
            getEffectiveBaseSystemPrompt(trimmedSkillsOnly, hasMcpTools = false),
        )
    }

    @Test
    fun getEffectiveBaseSystemPrompt_customPrompt_isPreserved() {
        val customPrompt = "Custom system prompt"

        assertEquals(
            customPrompt,
            getEffectiveBaseSystemPrompt(customPrompt, hasMcpTools = true),
        )
        assertEquals(
            customPrompt,
            getEffectiveBaseSystemPrompt(customPrompt, hasMcpTools = false),
        )
    }
}
