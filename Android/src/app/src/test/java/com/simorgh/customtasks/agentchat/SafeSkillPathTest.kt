package com.simorgh.customtasks.agentchat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeSkillPathTest {

    @Test
    fun isSafeSkillScriptName_normalAndPersianNames_returnTrue() {
        assertTrue(isSafeSkillScriptName("index.html"))
        assertTrue(isSafeSkillScriptName("اسکریپت.html"))
        assertTrue(isSafeSkillScriptName("my script.html"))
    }

    @Test
    fun isSafeSkillScriptName_emptyAndDotNames_returnFalse() {
        assertFalse(isSafeSkillScriptName(""))
        assertFalse(isSafeSkillScriptName("."))
        assertFalse(isSafeSkillScriptName(".."))
    }

    @Test
    fun isSafeSkillScriptName_separatorsAndSpecialCharacters_returnFalse() {
        assertFalse(isSafeSkillScriptName("folder/index.html"))
        assertFalse(isSafeSkillScriptName("""folder\index.html"""))
        assertFalse(isSafeSkillScriptName("index.html?version=1"))
        assertFalse(isSafeSkillScriptName("index.html#section"))
        assertFalse(isSafeSkillScriptName("index%2ehtml"))
    }

    @Test
    fun isSafeSkillAssetPath_relativePaths_returnTrue() {
        assertTrue(isSafeSkillAssetPath("index.html"))
        assertTrue(isSafeSkillAssetPath("assets/images/logo.png"))
        assertTrue(isSafeSkillAssetPath("./assets/logo.png"))
        assertTrue(isSafeSkillAssetPath("..hidden"))
        assertTrue(isSafeSkillAssetPath("file..html"))
    }

    @Test
    fun isSafeSkillAssetPath_emptyOrAbsolutePath_returnsFalse() {
        assertFalse(isSafeSkillAssetPath(""))
        assertFalse(isSafeSkillAssetPath("/assets/logo.png"))
    }

    @Test
    fun isSafeSkillAssetPath_parentSegment_returnsFalse() {
        assertFalse(isSafeSkillAssetPath("../secret.txt"))
        assertFalse(isSafeSkillAssetPath("assets/../secret.txt"))
        assertFalse(isSafeSkillAssetPath("assets/.."))
    }

    @Test
    fun isSafeSkillAssetPath_backslash_returnsFalse() {
        assertFalse(isSafeSkillAssetPath("""assets\logo.png"""))
        assertFalse(isSafeSkillAssetPath("""..\secret.txt"""))
    }
}
