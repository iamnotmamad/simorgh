package com.simorgh.customtasks.agentchat

import com.simorgh.proto.Skill
import org.junit.Assert.assertEquals
import org.junit.Test

class SkillContentAndSecretKeyTest {

    @Test
    fun getSkillContent_normalSkill_returnsFrontMatterAndInstructions() {
        val skill = Skill.newBuilder()
            .setName("translator")
            .setDescription("Translate text")
            .setInstructions("Translate the input faithfully.")
            .build()

        assertEquals(
            """
            ---
            name: translator
            description: Translate text
            ---

            Translate the input faithfully.
            """.trimIndent(),
            skill.getSkillContent(),
        )
    }

    @Test
    fun getSkillContent_emptyValues_preservesEmptyFields() {
        val skill = Skill.newBuilder()
            .setName("")
            .setDescription("")
            .setInstructions("")
            .build()

        assertEquals(
            "---\nname: \ndescription: \n---\n\n",
            skill.getSkillContent(),
        )
    }

    @Test
    fun getSkillContent_multilineInstructionsWithPercent_isNotReinterpreted() {
        val instructions = "Use %s and %1\$d literally.\nThen explain 100% of the result."
        val skill = Skill.newBuilder()
            .setName("formatter")
            .setDescription("Format text")
            .setInstructions(instructions)
            .build()

        assertEquals(
            "---\nname: formatter\ndescription: Format text\n---\n\n$instructions",
            skill.getSkillContent(),
        )
    }

    @Test
    fun getSkillSecretKey_normalName_addsPrefix() {
        assertEquals("skill___translator", getSkillSecretKey("translator"))
    }

    @Test
    fun getSkillSecretKey_persianAndSpacedName_isPreserved() {
        assertEquals("skill___مترجم فارسی", getSkillSecretKey("مترجم فارسی"))
        assertEquals("skill___my skill", getSkillSecretKey("my skill"))
    }

    @Test
    fun getSkillSecretKey_emptyName_returnsPrefixOnly() {
        assertEquals("skill___", getSkillSecretKey(""))
    }

    @Test
    fun getSkillSecretKey_uppercaseAndOuterSpaces_arePreserved() {
        assertEquals(
            "skill___  Translator  ",
            getSkillSecretKey("  Translator  "),
        )
    }
}
