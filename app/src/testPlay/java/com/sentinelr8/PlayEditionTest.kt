package com.sentinelr8

import com.sentinelr8.domain.model.SentinelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayEditionTest {
    @Test
    fun playHasItsOwnIdentityAndNoR8Bridge() {
        assertEquals("com.harkway.app", BuildConfig.APPLICATION_ID)
        assertEquals("Harkway", Edition.APP_NAME)
        assertTrue("store title limit", Edition.APP_NAME.length <= 30)
        assertFalse(Edition.HAS_R8_BRIDGE)
        assertFalse(Edition.sanitize(SentinelSettings(unidenR8Enabled = true)).unidenR8Enabled)
    }
}
