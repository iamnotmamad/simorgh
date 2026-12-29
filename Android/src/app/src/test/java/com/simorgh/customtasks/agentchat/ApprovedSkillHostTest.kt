package com.simorgh.customtasks.agentchat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovedSkillHostTest {

    @Test
    fun isHostApproved_validHttpsUrl_returnsTrue() {
        assertTrue(
            isHostApproved("https://simorgh-app.github.io/skills/example.json"),
        )
    }

    @Test
    fun isHostApproved_uppercaseSchemeAndHost_returnsTrue() {
        assertTrue(
            isHostApproved("HTTPS://SIMORGH-APP.GITHUB.IO/skills/example.json"),
        )
    }

    @Test
    fun isHostApproved_http_returnsFalse() {
        assertFalse(
            isHostApproved("http://simorgh-app.github.io/skills/example.json"),
        )
    }

    @Test
    fun isHostApproved_subdomain_returnsFalse() {
        assertFalse(
            isHostApproved("https://evil.simorgh-app.github.io/skills/example.json"),
        )
    }

    @Test
    fun isHostApproved_fakeHostSuffix_returnsFalse() {
        assertFalse(
            isHostApproved("https://simorgh-app.github.io.evil.com/skills/example.json"),
        )
        assertFalse(
            isHostApproved("https://not-simorgh-app.github.io/skills/example.json"),
        )
    }

    @Test
    fun isHostApproved_fakeUserInfo_returnsFalse() {
        assertFalse(
            isHostApproved("https://simorgh-app.github.io@evil.com/skills/example.json"),
        )
    }

    @Test
    fun isHostApproved_relativeOrMalformed_returnsFalse() {
        assertFalse(isHostApproved("/skills/example.json"))
        assertFalse(isHostApproved("simorgh-app.github.io/skills/example.json"))
        assertFalse(isHostApproved("https://simorgh-app.github.io/%zz"))
        assertFalse(isHostApproved(""))
    }

    @Test
    fun isHostApproved_portQueryAndFragmentOnApprovedHost_returnsTrue() {
        assertTrue(
            isHostApproved(
                "https://simorgh-app.github.io:443/skills/example.json?version=1#section",
            ),
        )
    }
}
