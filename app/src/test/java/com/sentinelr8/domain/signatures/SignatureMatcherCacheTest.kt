package com.sentinelr8.domain.signatures

import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SignatureMatcherCacheTest {

    // A fresh list instance: the matcher recompiles (and clears its caches) for it.
    private val rules = DefaultSignatureCatalog.defaultRules.toList()

    private fun router(mac: String, ssid: String?) = RawSignalObservation(
        macOrId = mac, nameOrSsid = ssid, rssi = -70, source = SignalSource.WIFI, timestampMs = 0L
    )

    @Test
    fun callersWithDifferentNotPoliceListsDoNotEvictEachOther() {
        // The fusion engine passes the driver's "not police" names, the drive log passed none.
        // One shared cache was cleared on every switch, i.e. on every packet.
        val obs = router("00:30:44:00:00:61", "R920-c3d")
        val driverList = setOf(CivilianSsidFilter.normalizeUserSsid("R920-c3d"))

        assertNotNull(SignatureMatcher.matchDetailed(obs, rules))
        assertNull(SignatureMatcher.matchDetailed(obs, rules, driverList))
        val missesAfterWarmUp = SignatureMatcher.cacheMisses

        repeat(50) {
            assertNotNull("No list: still a router hit", SignatureMatcher.matchDetailed(obs, rules))
            assertNull("Driver's list: still excluded", SignatureMatcher.matchDetailed(obs, rules, driverList))
        }
        assertEquals(
            "Alternating callers are served from their own caches",
            missesAfterWarmUp,
            SignatureMatcher.cacheMisses
        )
    }

    @Test
    fun anEqualSetIsTheSameCacheAndAChangedSetIsNot() {
        val obs = router("00:30:44:00:00:62", "R920-a1b")
        val list = setOf(CivilianSsidFilter.normalizeUserSsid("R920-a1b"))
        assertNull(SignatureMatcher.matchDetailed(obs, rules, list))
        val misses = SignatureMatcher.cacheMisses
        assertNull(SignatureMatcher.matchDetailed(obs, rules, HashSet(list)))
        assertEquals(misses, SignatureMatcher.cacheMisses)

        // The driver adds another name: this router's verdict is recomputed and stays excluded.
        val longer = list + CivilianSsidFilter.normalizeUserSsid("Other Fleet")
        assertNull(SignatureMatcher.matchDetailed(obs, rules, longer))
        assertEquals(misses + 1, SignatureMatcher.cacheMisses)
        // And removing every name brings the alert back.
        assertNotNull(SignatureMatcher.matchDetailed(obs, rules, emptySet()))
    }
}
