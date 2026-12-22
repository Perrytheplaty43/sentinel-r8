package com.sentinelr8

import com.sentinelr8.domain.model.SentinelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LabEditionTest {
    /** The build installed on the developer's phone: changing any of these orphans it. */
    @Test
    fun labKeepsTheInstalledIdentityAndEveryFeature() {
        assertEquals("com.sentinelr8", BuildConfig.APPLICATION_ID)
        assertEquals("Sentinel R8", Edition.APP_NAME)
        assertEquals("Sentinel", Edition.SHORT_NAME)
        assertEquals("sentinel-r8", Edition.FILE_PREFIX)
        assertTrue(Edition.HAS_R8_BRIDGE)
        val s = SentinelSettings(unidenR8Enabled = true)
        assertSame(s, Edition.sanitize(s))
    }
}
