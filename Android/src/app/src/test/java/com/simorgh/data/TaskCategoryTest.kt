package com.simorgh.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskCategoryTest {

    @Test
    fun categories_llmAndClassicalMl_haveDifferentLabelResources() {
        assertEquals("llm", Category.LLM.id)
        assertEquals("classical_ml", Category.CLASSICAL_ML.id)
        assertNotNull(Category.LLM.labelStringRes)
        assertNotNull(Category.CLASSICAL_ML.labelStringRes)
        assertNotEquals(
            Category.LLM.labelStringRes,
            Category.CLASSICAL_ML.labelStringRes,
        )
    }

    @Test
    fun allowCapability_modelAllowsTask_returnsTrue() {
        val task = task(id = BuiltInTaskId.LLM_CHAT)
        val model = Model(
            name = "Model",
            capabilityToTaskTypes = mapOf(
                ModelCapability.LLM_THINKING to listOf(BuiltInTaskId.LLM_CHAT),
            ),
        )

        assertTrue(task.allowCapability(ModelCapability.LLM_THINKING, model))
    }

    @Test
    fun allowCapability_modelAllowsDifferentTask_returnsFalse() {
        val task = task(id = BuiltInTaskId.LLM_CHAT)
        val model = Model(
            name = "Model",
            capabilityToTaskTypes = mapOf(
                ModelCapability.LLM_THINKING to listOf(BuiltInTaskId.LLM_PROMPT_LAB),
            ),
        )

        assertFalse(task.allowCapability(ModelCapability.LLM_THINKING, model))
    }

    @Test
    fun allowCapability_missingCapability_returnsFalse() {
        val task = task(id = BuiltInTaskId.LLM_CHAT)
        val model = Model(name = "Model")

        assertFalse(task.allowCapability(ModelCapability.SPECULATIVE_DECODING, model))
    }

    @Test
    fun isLegacyTasks_builtInIds_matchExpectedValues() {
        assertTrue(isLegacyTasks(BuiltInTaskId.LLM_CHAT))
        assertTrue(isLegacyTasks(BuiltInTaskId.LLM_PROMPT_LAB))
        assertTrue(isLegacyTasks(BuiltInTaskId.LLM_ASK_IMAGE))
        assertTrue(isLegacyTasks(BuiltInTaskId.LLM_ASK_AUDIO))
        assertTrue(isLegacyTasks(BuiltInTaskId.LLM_AGENT_CHAT))

        assertFalse(isLegacyTasks(BuiltInTaskId.LLM_TRANSLATE))
        assertFalse(isLegacyTasks(BuiltInTaskId.LLM_MOBILE_ACTIONS))
        assertFalse(isLegacyTasks(BuiltInTaskId.MP_SCRAPBOOK))
    }

    @Test
    fun isLegacyTasks_unknownId_returnsFalse() {
        assertFalse(isLegacyTasks("unknown_task"))
    }

    private fun task(id: String): Task {
        return Task(
            id = id,
            label = "Task",
            category = Category.LLM,
            description = "Description",
            models = mutableListOf(),
        )
    }
}
