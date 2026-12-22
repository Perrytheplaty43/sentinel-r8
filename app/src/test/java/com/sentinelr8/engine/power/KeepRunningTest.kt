package com.sentinelr8.engine.power

import android.app.ApplicationExitInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepRunningTest {
    @Test
    fun eachMakerGetsItsOwnSteps() {
        val samsung = KeepRunningGuide.forMaker("samsung", "Harkway")
        assertEquals("https://dontkillmyapp.com/samsung", samsung.url)
        assertTrue(samsung.steps.any { "Never auto sleeping" in it })
        for (m in listOf("Xiaomi", "Redmi", "POCO")) {
            assertTrue(m, KeepRunningGuide.forMaker(m, "Harkway").steps.any { "Autostart" in it })
        }
        assertEquals("https://dontkillmyapp.com/oneplus", KeepRunningGuide.forMaker("OnePlus", "Harkway").url)
    }

    @Test
    fun anUnknownMakerStillGetsTheAndroidSetting() {
        val g = KeepRunningGuide.forMaker("Google", "Harkway")
        assertEquals("", g.maker)
        assertEquals(1, g.steps.size)
    }

    @Test
    fun onlyEndingsThePhoneChoseAreReported() {
        assertTrue(ScanSessionWatch.endedByPhone(ApplicationExitInfo.REASON_LOW_MEMORY))
        assertTrue(ScanSessionWatch.endedByPhone(ApplicationExitInfo.REASON_SIGNALED))
        assertFalse(ScanSessionWatch.endedByPhone(ApplicationExitInfo.REASON_USER_REQUESTED))
        assertFalse(ScanSessionWatch.endedByPhone(ApplicationExitInfo.REASON_CRASH))
        assertFalse(ScanSessionWatch.endedByPhone(ApplicationExitInfo.REASON_PACKAGE_UPDATED))
    }
}
