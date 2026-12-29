package com.simorgh.customtasks.agentchat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovedMcpHostTest {

    @Test
    fun isMcpHostApproved_exactHost_returnsTrue() {
        assertTrue(isMcpHostApproved("https://googleapis.com/mcp"))
    }

    @Test
    fun isMcpHostApproved_realSubdomain_returnsTrue() {
        assertTrue(isMcpHostApproved("https://aiplatform.googleapis.com/mcp"))
    }

    @Test
    fun isMcpHostApproved_uppercaseSchemeAndHost_returnsTrue() {
        assertTrue(isMcpHostApproved("HTTPS://AIPLATFORM.GOOGLEAPIS.COM/mcp"))
    }

    @Test
    fun isMcpHostApproved_http_returnsFalse() {
        assertFalse(isMcpHostApproved("http://aiplatform.googleapis.com/mcp"))
    }

    @Test
    fun isMcpHostApproved_fakeHostSuffix_returnsFalse() {
        assertFalse(isMcpHostApproved("https://googleapis.com.evil.com/mcp"))
    }

    @Test
    fun isMcpHostApproved_similarHostName_returnsFalse() {
        assertFalse(isMcpHostApproved("https://evilgoogleapis.com/mcp"))
    }

    @Test
    fun isMcpHostApproved_fakeUserInfo_returnsFalse() {
        assertFalse(isMcpHostApproved("https://googleapis.com@evil.com/mcp"))
    }

    @Test
    fun isMcpHostApproved_relativeOrMalformed_returnsFalse() {
        assertFalse(isMcpHostApproved("/mcp"))
        assertFalse(isMcpHostApproved("googleapis.com/mcp"))
        assertFalse(isMcpHostApproved("https://googleapis.com/%zz"))
        assertFalse(isMcpHostApproved(""))
    }

    @Test
    fun isMcpHostApproved_portQueryAndFragmentOnApprovedHost_returnsTrue() {
        assertTrue(
            isMcpHostApproved(
                "https://aiplatform.googleapis.com:443/mcp?version=1#section",
            ),
        )
    }
}
