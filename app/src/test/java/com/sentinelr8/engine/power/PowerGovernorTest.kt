package com.sentinelr8.engine.power

import com.sentinelr8.engine.readiness.StatusSpeech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerGovernorTest {

    private fun heat(status: Int, headroom: Float? = null) = PowerInputs(thermalStatus = status, headroom = headroom)

    @Test
    fun thermalStatusAndHeadroomMapToLevels() {
        assertEquals(PowerLevel.NORMAL, PowerGovernor.evaluate(heat(1)).level)
        assertEquals(PowerLevel.WARM, PowerGovernor.evaluate(heat(2)).level)
        assertEquals(PowerLevel.HOT, PowerGovernor.evaluate(heat(3)).level)
        assertEquals(PowerLevel.CRITICAL, PowerGovernor.evaluate(heat(5)).level)
        // The forecast warns before the status changes.
        assertEquals(PowerLevel.WARM, PowerGovernor.evaluate(heat(0, 0.9f)).level)
        assertEquals(PowerLevel.HOT, PowerGovernor.evaluate(heat(1, 1.05f)).level)
        assertEquals(PowerLevel.NORMAL, PowerGovernor.evaluate(heat(0, Float.NaN)).level)
        assertEquals(PowerReason.HEAT, PowerGovernor.evaluate(heat(3)).reason)
    }

    @Test
    fun lowBatteryCountsOnlyWhenNotCharging() {
        val low = PowerInputs(thermalStatus = 0, batteryPercent = 8, charging = false)
        assertEquals(PowerState(PowerLevel.HOT, PowerReason.BATTERY), PowerGovernor.evaluate(low))
        assertEquals(PowerLevel.NORMAL, PowerGovernor.evaluate(low.copy(charging = true)).level)
        assertEquals(PowerLevel.WARM, PowerGovernor.evaluate(low.copy(batteryPercent = 18)).level)
        assertEquals(
            PowerState(PowerLevel.WARM, PowerReason.POWER_SAVER),
            PowerGovernor.evaluate(PowerInputs(thermalStatus = 0, powerSaveMode = true))
        )
        // Heat wins a tie.
        assertEquals(PowerReason.HEAT, PowerGovernor.evaluate(low.copy(thermalStatus = 3)).reason)
    }

    @Test
    fun stepsUpAtOnceAndDownOnlyAfterTheCooldown() {
        val g = PowerGovernor(cooldownMs = 60_000L)
        assertEquals(PowerLevel.HOT, g.update(heat(3), 0L).level)
        assertEquals(PowerLevel.HOT, g.update(heat(0), 1_000L).level)
        assertEquals(PowerLevel.HOT, g.update(heat(0), 50_000L).level)
        // A hot reading in between restarts the cooldown.
        g.update(heat(3), 55_000L)
        assertEquals(PowerLevel.HOT, g.update(heat(0), 62_000L).level)
        assertEquals(PowerLevel.NORMAL, g.update(heat(0), 122_000L).level)
        assertEquals(PowerLevel.CRITICAL, g.update(heat(4), 123_000L).level)
    }

    @Test
    fun plansNeverStopPatrolRadiosAndOnlyDoLessAsItHeatsUp() {
        val plans = PowerLevel.values().map { PowerGovernor.plan(it) }
        assertFalse(plans[0].bleBalanced || plans[0].reducedMotion || plans[0].adsbPaused)
        assertTrue(plans[1].reducedMotion && !plans[1].bleBalanced)
        assertTrue(plans[2].bleBalanced && plans[2].wifiMinIntervalMs > 0)
        assertTrue(plans[3].adsbPaused && plans[3].wifiMinIntervalMs >= plans[2].wifiMinIntervalMs)
        assertEquals("PHONE HOT • REDUCED SCANNING", PowerGovernor.hudText(PowerState(PowerLevel.HOT, PowerReason.HEAT), null))
        assertEquals("BATTERY 9% • REDUCED SCANNING", PowerGovernor.hudText(PowerState(PowerLevel.HOT, PowerReason.BATTERY), 9))
        assertNull(PowerGovernor.hudText(PowerState.NORMAL, 50))
    }

    @Test
    fun announcesHotOnceAndTheReturnToFullScanning() {
        val a = PowerAnnouncer()
        val said = mutableListOf<String>()
        val speak: (String) -> StatusSpeech = { said += it; StatusSpeech.SPOKEN }
        a.onState(PowerState(PowerLevel.WARM, PowerReason.HEAT)); a.tick(speak)
        assertTrue("WARM is silent", said.isEmpty())
        a.onState(PowerState(PowerLevel.HOT, PowerReason.HEAT)); a.tick(speak)
        a.onState(PowerState(PowerLevel.HOT, PowerReason.HEAT)); a.tick(speak)
        a.onState(PowerState.NORMAL); a.tick(speak)
        assertEquals(listOf("Phone is hot. Reduced scanning.", "Full scanning resumed."), said)
    }

    @Test
    fun aBusyVoiceKeepsTheLineForTheNextTick() {
        val a = PowerAnnouncer()
        a.onState(PowerState(PowerLevel.CRITICAL, PowerReason.HEAT))
        a.tick { StatusSpeech.BUSY }
        var said: String? = null
        a.tick { said = it; StatusSpeech.SPOKEN }
        assertEquals("Phone is very hot. Scanning for patrols only.", said)
    }
}
