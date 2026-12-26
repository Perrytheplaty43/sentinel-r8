package com.sentinelr8.engine.location

import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.domain.model.MatchEvidence
import com.sentinelr8.domain.signatures.MatchResult
import com.sentinelr8.domain.signatures.SignatureMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenerAlertsTest {
    private val rules = DefaultSignatureCatalog.defaultRules

    private fun shown(address: String, name: String?): ListenerAlerts.Shown {
        val m = SignatureMatcher.matchDetailed(RawSignalObservation(macOrId = address, nameOrSsid = name, rssi = -70, source = SignalSource.WIFI), rules)
        assertNotNull("the rules match $name", m)
        return ListenerAlerts.of(m!!)
    }

    @Test
    fun aRouterTheAppOnlyShowsIsNeverWordedAsPatrol() {
        // A fleet's name, a fire engine's, an ambulance's on a router of a common make: the app shows these and never speaks them.
        for ((address, name) in listOf("D4:13:F8:00:00:05" to "rc", "00:30:44:00:00:06" to "XY_ABC_private", "00:30:44:00:00:03" to "ABCFD", "00:30:44:00:00:04" to "GMREPCR")) {
            val s = shown(address, name)
            assertFalse("$name is not about patrol", s.patrol)
            assertTrue("$name says so: ${s.label}", s.label.endsWith(", not patrol"))
            assertFalse("$name is not called a patrol router: ${s.label}", s.label.startsWith("Patrol"))
        }
    }

    @Test
    fun aRouterTheAppWouldSpeakKeepsItsPatrolWording() {
        // A hidden name, a maker's own default name, a patrol name: these alert as before.
        for ((address, name) in listOf("00:30:44:00:00:0A" to "R920-a1b-5g", "00:30:44:00:00:0C" to "SPD Unit 4", "00:30:44:00:00:27" to null)) {
            val s = shown(address, name)
            assertTrue("$name is about patrol", s.patrol)
            assertEquals("Patrol router", s.label)
        }
    }

    @Test
    fun noWiFiHearingIsEverWordedAsBluetooth() {
        // Every rule that can match a Wi-Fi hearing, through a made-up match of it.
        for (rule in rules) {
            val s = ListenerAlerts.of(MatchResult(rule, MatchEvidence.values().first(), "", rule.baseConfidence, false))
            assertFalse("${rule.id}: ${s.label}", s.label.contains("Bluetooth", ignoreCase = true))
            assertTrue(rule.id, s.label.isNotBlank())
        }
    }
}
